package org.schabi.newpipe.download

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.util.Log
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import com.nononsenseapps.filepicker.Utils
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.disposables.CompositeDisposable
import java.io.IOException
import org.schabi.newpipe.MainActivity
import org.schabi.newpipe.R
import org.schabi.newpipe.local.downloads.FolderScanManager
import org.schabi.newpipe.qr.QrScanActivity
import org.schabi.newpipe.settings.NewPipeSettings
import org.schabi.newpipe.streams.io.NoFileManagerSafeGuard
import org.schabi.newpipe.streams.io.StoredDirectoryHelper
import org.schabi.newpipe.streams.io.StoredFileHelper
import org.schabi.newpipe.util.FilePickerActivityHelper
import org.schabi.newpipe.util.KEY_FROM_DOWNLOADS
import org.schabi.newpipe.util.KEY_OPEN_PLAYLISTS
import org.schabi.newpipe.util.KEY_OPEN_SEARCH
import org.schabi.newpipe.util.KEY_SERVICE_ID
import org.schabi.newpipe.util.NavigationHelper
import org.schabi.newpipe.util.ServiceHelper
import org.schabi.newpipe.windtunnel.Choice
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.WindTunnelTheme
import us.shandian.giga.get.DownloadMission
import us.shandian.giga.get.Mission
import us.shandian.giga.service.DownloadManager
import us.shandian.giga.service.DownloadManagerService

/** The downloads page, which is also the app's start page. */
class DownloadActivity :
    AppCompatActivity(),
    DownloadsEvents {

    private val downloads by viewModels<DownloadsViewModel>()
    private val actions = MissionActions(this)
    private val disposables = CompositeDisposable()

    /** The failed download that is waiting for a new place to save to. */
    private var missionWithoutFile: DownloadMission? = null

    private val downloadFolderPicker = registerForActivityResult(StartActivityForResult(), ::onDownloadFolderPicked)
    private val scanFolderPicker = registerForActivityResult(StartActivityForResult(), ::onScanFolderPicked)
    private val saveAsPicker = registerForActivityResult(StartActivityForResult(), ::onSaveAsPicked)

    override fun onCreate(savedInstanceState: Bundle?) {
        startService(Intent(this, DownloadManagerService::class.java))
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        super.onCreate(savedInstanceState)

        setContent {
            val state by downloads.state.collectAsState()
            val progress by downloads.progress.collectAsState()
            val durations by downloads.durations.collectAsState()
            val pendingDelete by downloads.pendingDelete.collectAsState()
            WindTunnelTheme { DownloadsScreen(state, progress, durations, pendingDelete, this) }
        }

        if (savedInstanceState == null) promptForDownloadFolderIfNeeded()
    }

    override fun onStart() {
        super.onStart()
        downloads.setVisible(true)
    }

    override fun onStop() {
        super.onStop()
        downloads.setVisible(false)
    }

    override fun onDestroy() {
        super.onDestroy()
        disposables.clear()
        actions.dispose()
    }

    // ------------------------------------------------------------------ what the page asks for

    override fun play(episode: Episode) = actions.play(episode)

    override fun scanQr() = startActivity(Intent(this, QrScanActivity::class.java))

    override fun scanFolder() = NoFileManagerSafeGuard.launchSafe(scanFolderPicker, StoredDirectoryHelper.getPicker(this), TAG, this)

    override fun openSearch() = openMain(KEY_OPEN_SEARCH)

    override fun openPlaylists() = openMain(KEY_OPEN_PLAYLISTS)

    override fun openSettings() = NavigationHelper.openSettings(this)

    private fun openMain(destination: String) = startActivity(
        Intent(this, MainActivity::class.java)
            .putExtra(destination, true)
            .putExtra(KEY_FROM_DOWNLOADS, true)
            .putExtra(KEY_SERVICE_ID, ServiceHelper.getSelectedServiceId(this))
    )

    override fun startAll() = downloads.startAll()

    override fun pauseAll() = downloads.pauseAll()

    override fun share(missions: List<Mission>) = actions.share(missions)

    override fun delete(missions: List<Mission>) = downloads.delete(missions)

    override fun undoDelete() = downloads.undoDelete()

    override fun needDuration(episode: Episode) = downloads.requestDuration(episode)

    override fun clearHistory() {
        AlertDialog.Builder(this)
            .setTitle(R.string.clear_download_history)
            .setMessage(R.string.confirm_prompt)
            // the buttons swap their usual meaning to end up in a sensible order
            .setNegativeButton(R.string.clear_download_history) { _, _ -> downloads.forgetFinished() }
            .setNeutralButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete_downloaded_files) { _, _ -> confirmDeletingAllFiles() }
            .show()
    }

    private fun confirmDeletingAllFiles() {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_downloaded_files_confirm)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok) { _, _ -> downloads.deleteAllFinished() }
            .show()
    }

    override fun choicesFor(episode: Episode): List<Choice> {
        val mission = episode.mission ?: return emptyList()
        val choices = ArrayList<Choice>()
        fun add(label: Int, icon: ImageVector? = null, checked: Boolean = false, onPick: () -> Unit) {
            choices += Choice(getString(label), icon, checked, onPick)
        }

        val failed = { active: DownloadMission -> active.errCode != DownloadMission.ERROR_NOTHING }
        if (mission is DownloadMission) {
            when {
                mission.hasInvalidStorage() -> {
                    add(R.string.retry, WindTunnelIcons.Retry) { retry(mission) }
                    if (failed(mission)) add(R.string.show_error, WindTunnelIcons.Warning) { actions.showError(mission) }
                }

                mission.isPsRunning -> if (
                    mission.errCode == DownloadMission.ERROR_INSUFFICIENT_STORAGE ||
                    mission.errCode == DownloadMission.ERROR_POSTPROCESSING_HOLD
                ) {
                    add(R.string.retry, WindTunnelIcons.Retry) { retry(mission) }
                    add(R.string.show_error, WindTunnelIcons.Warning) { actions.showError(mission) }
                    add(R.string.cancel, WindTunnelIcons.Close) { mission.psContinue(false) }
                }

                mission.running -> add(if (mission.unknownLength) R.string.stop else R.string.pause, WindTunnelIcons.Pause) {
                    downloads.pause(mission)
                }

                else -> {
                    if (!mission.isPsFailed && mission.urls.isNotEmpty()) {
                        add(R.string.downloads_resume, WindTunnelIcons.Play) { downloads.resume(mission) }
                        add(R.string.enqueue, WindTunnelIcons.Queue, mission.enqueued) { downloads.setQueued(mission, !mission.enqueued) }
                    }
                    if (failed(mission)) add(R.string.show_error, WindTunnelIcons.Warning) { actions.showError(mission) }
                }
            }
        } else {
            add(R.string.share, WindTunnelIcons.Share) { share(listOf(mission)) }
        }

        if (!mission.source.isNullOrEmpty()) {
            add(R.string.show_info, WindTunnelIcons.Info) { actions.showInfo(mission) }
            if (mission !is DownloadMission) add(R.string.download_captions, WindTunnelIcons.Captions) { actions.downloadCaptions(mission) }
        }
        if (mission !is DownloadMission) {
            for ((name, id) in listOf(R.string.md5 to R.id.md5, R.string.sha1 to R.id.sha1)) {
                choices += Choice(getString(R.string.downloads_copy_checksum, getString(name)), WindTunnelIcons.Hash) { actions.copyChecksum(mission, id) }
            }
        }
        // a running download has to be paused before it can go
        if (mission !is DownloadMission || mission.hasInvalidStorage() || (!mission.running && !mission.isPsRunning)) {
            add(R.string.delete, WindTunnelIcons.Delete) { delete(listOf(mission)) }
        }
        return choices
    }

    // ------------------------------------------------------------------ retrying failed downloads

    private fun retry(mission: DownloadMission) {
        if (mission.isPsRunning) {
            mission.psContinue(true)
            return
        }
        downloads.manager?.tryRecover(mission)
        if (mission.storage.isInvalid) askWhereToSave(mission) else downloads.recover(mission)
    }

    private fun askWhereToSave(mission: DownloadMission) {
        missionWithoutFile = mission
        val start = if (NewPipeSettings.useStorageAccessFramework(this)) {
            null
        } else {
            val folder = if (mission.storage.type == DownloadManager.TAG_AUDIO) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
            Uri.parse(NewPipeSettings.getDir(folder).absolutePath)
        }
        NoFileManagerSafeGuard.launchSafe(
            saveAsPicker,
            StoredFileHelper.getNewPicker(this, mission.storage.name, mission.storage.type, start),
            TAG,
            this
        )
    }

    private fun onSaveAsPicked(result: ActivityResult) {
        val mission = missionWithoutFile ?: return
        val picked = result.data?.data
        if (result.resultCode != RESULT_OK || picked == null) return
        try {
            val uri = if (picked.authority != null && FilePickerActivityHelper.isOwnFileUri(this, picked)) {
                Uri.fromFile(Utils.getFileForUri(picked))
            } else {
                picked
            }
            mission.storage = StoredFileHelper(this, null, uri, mission.storage.tag)
            downloads.recover(mission)
        } catch (e: IOException) {
            Log.e(TAG, "Could not use the new file", e)
            Toast.makeText(this, R.string.general_error, Toast.LENGTH_LONG).show()
        }
    }

    // ------------------------------------------------------------------ folders

    private fun promptForDownloadFolderIfNeeded() {
        val current = PreferenceManager.getDefaultSharedPreferences(this).getString(getString(R.string.download_path_video_key), null)
        if (current.isNullOrEmpty()) {
            NoFileManagerSafeGuard.launchSafe(downloadFolderPicker, StoredDirectoryHelper.getPicker(this), TAG, this)
        }
    }

    private fun onDownloadFolderPicked(result: ActivityResult) {
        val uri = result.data?.data
        if (result.resultCode != RESULT_OK || uri == null) return
        try {
            grantUriPermission(packageName, uri, StoredDirectoryHelper.PERMISSION_FLAGS)
            if (!StoredDirectoryHelper(this, uri, null).canWrite()) {
                Log.w(TAG, "Picked folder not writable: $uri")
                return
            }
        } catch (e: IOException) {
            Log.e(TAG, "Error acquiring folder URI: $uri", e)
            return
        }
        PreferenceManager.getDefaultSharedPreferences(this).edit {
            putString(getString(R.string.download_path_video_key), uri.toString())
            putString(getString(R.string.download_path_audio_key), uri.toString())
        }
    }

    private fun onScanFolderPicked(result: ActivityResult) {
        val uri = result.data?.data
        if (result.resultCode != RESULT_OK || uri == null) return
        Toast.makeText(this, R.string.folder_scan_scanning, Toast.LENGTH_SHORT).show()
        disposables.add(
            FolderScanManager.scanFolder(this, uri)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                    { Toast.makeText(this, getString(R.string.folder_scan_result, it.total, it.withYouTubeId), Toast.LENGTH_LONG).show() },
                    {
                        Log.e(TAG, "Folder scan failed", it)
                        Toast.makeText(this, R.string.folder_scan_failed, Toast.LENGTH_SHORT).show()
                    }
                )
        )
    }

    companion object {
        private const val TAG = "DownloadActivity"
    }
}
