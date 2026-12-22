package org.schabi.newpipe.download

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.preference.PreferenceManager
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.disposables.CompositeDisposable
import io.reactivex.rxjava3.schedulers.Schedulers
import java.io.File
import java.io.IOException
import java.net.URI
import org.schabi.newpipe.BuildConfig
import org.schabi.newpipe.R
import org.schabi.newpipe.error.ErrorInfo
import org.schabi.newpipe.error.ErrorUtil
import org.schabi.newpipe.error.UserAction
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.SubtitlesStream
import org.schabi.newpipe.player.LocalPlayerActivity
import org.schabi.newpipe.streams.io.StoredDirectoryHelper
import org.schabi.newpipe.streams.io.StoredFileHelper
import org.schabi.newpipe.util.ExtractorHelper
import org.schabi.newpipe.util.FilenameUtils
import org.schabi.newpipe.util.ListHelper
import org.schabi.newpipe.util.NavigationHelper
import org.schabi.newpipe.util.SubtitleHelper
import org.schabi.newpipe.util.WatchProgressHelper
import org.schabi.newpipe.util.external_communication.ShareUtils
import us.shandian.giga.get.DownloadMission
import us.shandian.giga.get.Mission
import us.shandian.giga.get.MissionRecoveryInfo
import us.shandian.giga.postprocessing.Postprocessing
import us.shandian.giga.service.DownloadManager
import us.shandian.giga.service.DownloadManagerService
import us.shandian.giga.util.Utility

/** What can be done with an entry of the downloads page besides pausing and deleting it. */
class MissionActions(private val activity: AppCompatActivity) {

    private val disposables = CompositeDisposable()

    fun dispose() = disposables.clear()

    fun play(episode: Episode) {
        val mission = episode.finished
        val uri = when {
            episode.imported != null -> Uri.parse(episode.imported.fileUri)
            mission == null || isMissing(mission) -> return
            else -> playableUri(activity, mission) ?: return
        }
        activity.startActivity(
            Intent(activity, LocalPlayerActivity::class.java)
                .setData(uri)
                .putExtra(LocalPlayerActivity.EXTRA_TITLE, episode.title)
                .putExtra(LocalPlayerActivity.EXTRA_CHANNEL, episode.channel)
                .putExtra(LocalPlayerActivity.EXTRA_VIDEO_ID, episode.videoId)
                // no new task: it would open inside the floating window of another video
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
    }

    fun share(missions: List<Mission>) {
        val files = missions.filterNot(::isMissing).mapNotNull { mission -> playableUri(activity, mission)?.let { it to mimeType(mission) } }
        if (files.isEmpty()) return
        val send = if (files.size == 1) {
            Intent(Intent.ACTION_SEND).setType(files[0].second).putExtra(Intent.EXTRA_STREAM, files[0].first)
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE)
                .setType(files.map { it.second.substringBefore('/') }.distinct().singleOrNull()?.let { "$it/*" } ?: DEFAULT_MIME_TYPE)
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(files.map { it.first }))
        }.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        val chooser = Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // newer versions ignore the title of the chooser
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.O_MR1) {
            chooser.putExtra(Intent.EXTRA_TITLE, activity.getString(R.string.share_dialog_title))
        }
        activity.startActivity(chooser)
    }

    fun showInfo(mission: Mission) {
        try {
            activity.startActivity(
                NavigationHelper.getIntentByLink(activity, mission.source).addFlags(Intent.FLAG_ACTIVITY_PREVIOUS_IS_TOP)
            )
        } catch (e: ExtractionException) {
            Log.w(TAG, "Selected item has an invalid source", e)
        }
    }

    /** Computes a checksum in the background and copies it. [algorithm] is R.id.md5 or R.id.sha1. */
    fun copyChecksum(mission: Mission, @IdRes algorithm: Int) {
        if (isMissing(mission)) return
        val storage = mission.storage
        val notifications = ContextCompat.getSystemService(activity, NotificationManager::class.java)
        notifications?.notify(
            HASH_NOTIFICATION_ID,
            NotificationCompat.Builder(activity, activity.getString(R.string.hash_channel_id))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setSmallIcon(R.drawable.ic_newpipe_triangle_white)
                .setContentTitle(activity.getString(R.string.msg_calculating_hash))
                .setContentText(activity.getString(R.string.msg_wait))
                .setProgress(0, 0, true)
                .setOngoing(true)
                .build()
        )
        disposables.add(
            Single.fromCallable { Utility.checksum(storage, algorithm) }
                .subscribeOn(Schedulers.computation())
                .observeOn(AndroidSchedulers.mainThread())
                .doFinally { notifications?.cancel(HASH_NOTIFICATION_ID) }
                .subscribe(
                    { ShareUtils.copyToClipboard(activity, it) },
                    {
                        Log.e(TAG, "Checksum failed", it)
                        toast(R.string.general_error)
                    }
                )
        )
    }

    // ------------------------------------------------------------------ captions

    fun downloadCaptions(mission: Mission) {
        val url = mission.source?.ifEmpty { null } ?: return
        toast(R.string.download_captions_fetching)
        disposables.add(
            ExtractorHelper.getStreamInfo(0, url, false)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ pickCaptions(mission, it) }, {
                    Log.e(TAG, "Failed to fetch stream info for captions", it)
                    toast(R.string.general_error)
                })
        )
    }

    private fun pickCaptions(mission: Mission, info: StreamInfo) {
        val captions = ListHelper.getStreamsOfSpecifiedDelivery(info.subtitles, DeliveryMethod.PROGRESSIVE_HTTP)
        if (captions.isEmpty()) {
            toast(R.string.download_captions_no_subtitles)
            return
        }
        val labels = captions.map { it.languageTag + if (it.isAutoGenerated) " (auto)" else "" }.toTypedArray()
        AlertDialog.Builder(activity)
            .setTitle(R.string.download_captions_pick_language)
            .setItems(labels) { _, which -> startCaptionDownload(mission, info, captions[which]) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun startCaptionDownload(mission: Mission, info: StreamInfo, stream: SubtitlesStream) {
        val folder = PreferenceManager.getDefaultSharedPreferences(activity)
            .getString(activity.getString(R.string.download_path_video_key), null)
        if (folder.isNullOrEmpty()) {
            toast(R.string.no_dir_yet)
            return
        }

        val format = stream.format
        val convert = format == MediaFormat.TTML
        val extension = if (convert) MediaFormat.SRT.suffix else format?.suffix ?: "vtt"
        val mime = if (convert) MediaFormat.SRT.mimeType else format?.mimeType ?: "text/vtt"
        val fileName = activity.getString(
            R.string.caption_file_name,
            FilenameUtils.createFilename(activity, info.name),
            stream.languageTag
        ) + "." + extension

        try {
            val directory = StoredDirectoryHelper(activity, Uri.parse(folder), DownloadManager.TAG_VIDEO)
            if (!directory.mkdirs()) {
                toast(R.string.error_path_creation)
                return
            }
            val file: StoredFileHelper? = directory.createFile(fileName, mime)
            if (file == null || !file.canWrite()) {
                toast(R.string.error_file_creation)
                return
            }
            DownloadManagerService.startMission(
                activity, arrayOf(stream.content), file, 's', 1, info,
                if (convert) Postprocessing.ALGORITHM_TTML_CONVERTER else null,
                if (convert) arrayOf(MediaFormat.TTML.suffix, "false") else null,
                0, arrayListOf(MissionRecoveryInfo(stream))
            )
            WatchProgressHelper.extractYouTubeVideoId(mission.source)?.let {
                SubtitleHelper.storeSubtitleUri(activity, it, file.uri)
            }
            toast(R.string.download_has_started)
        } catch (e: IOException) {
            Log.e(TAG, "Failed to set up caption storage", e)
            toast(R.string.general_error)
        }
    }

    // ------------------------------------------------------------------ errors

    fun showError(mission: DownloadMission) {
        val code = mission.errCode
        val http = code in 100..599
        if (code == DownloadMission.ERROR_NOTHING) return
        if (code == DownloadMission.ERROR_POSTPROCESSING || code == DownloadMission.ERROR_POSTPROCESSING_HOLD) {
            report(mission, UserAction.DOWNLOAD_POSTPROCESSING, R.string.error_postprocessing_failed)
            return
        }

        val known = KNOWN_ERRORS[code]
        val message = when {
            known != null -> activity.getString(known)

            http -> "HTTP $code"

            mission.errObject != null -> {
                report(mission, UserAction.DOWNLOAD_FAILED, R.string.general_error)
                return
            }

            else -> activity.getString(R.string.msg_error)
        }

        AlertDialog.Builder(activity)
            .setTitle(mission.storage?.name)
            .setMessage(message)
            .setNegativeButton(R.string.ok, null)
            .apply {
                if (mission.errObject != null && !http) {
                    setPositiveButton(R.string.error_report_title) { _, _ ->
                        report(mission, UserAction.DOWNLOAD_FAILED, known ?: R.string.general_error)
                    }
                }
            }
            .show()
    }

    private fun report(mission: DownloadMission, action: UserAction, @StringRes reason: Int) {
        val request = "${mission.source} [${mission.recoveryInfo.orEmpty().joinToString(" ")}]"
        val service = try {
            NewPipe.getServiceByUrl(mission.source).serviceId
        } catch (_: Exception) {
            null
        }
        ErrorUtil.createNotification(
            activity,
            ErrorInfo(ErrorInfo.throwableToStringList(mission.errObject), action, request, service, reason)
        )
    }

    private fun isMissing(mission: Mission): Boolean {
        if (mission.storage?.existsAsFile() == true) return false
        toast(R.string.missing_file)
        return true
    }

    private fun toast(@StringRes text: Int) = Toast.makeText(activity, text, Toast.LENGTH_SHORT).show()

    companion object {
        private const val TAG = "MissionActions"
        private const val DEFAULT_MIME_TYPE = "*/*"
        private const val HASH_NOTIFICATION_ID = 123790

        private val KNOWN_ERRORS = mapOf(
            416 to R.string.error_http_unsupported_range,
            404 to R.string.error_http_not_found,
            DownloadMission.ERROR_HTTP_NO_CONTENT to R.string.error_http_no_content,
            DownloadMission.ERROR_FILE_CREATION to R.string.error_file_creation,
            DownloadMission.ERROR_PATH_CREATION to R.string.error_path_creation,
            DownloadMission.ERROR_PERMISSION_DENIED to R.string.permission_denied,
            DownloadMission.ERROR_SSL_EXCEPTION to R.string.error_ssl_exception,
            DownloadMission.ERROR_UNKNOWN_HOST to R.string.error_unknown_host,
            DownloadMission.ERROR_CONNECT_HOST to R.string.error_connect_host,
            DownloadMission.ERROR_POSTPROCESSING_STOPPED to R.string.error_postprocessing_stopped,
            DownloadMission.ERROR_INSUFFICIENT_STORAGE to R.string.error_insufficient_storage_left,
            DownloadMission.ERROR_PROGRESS_LOST to R.string.error_progress_lost,
            DownloadMission.ERROR_TIMEOUT to R.string.error_timeout,
            DownloadMission.ERROR_RESOURCE_GONE to R.string.error_download_resource_gone
        )

        /** An address other apps (and the local player) may read the file from. */
        fun playableUri(context: Context, mission: Mission): Uri? {
            val storage = mission.storage?.takeIf { !it.isInvalid } ?: return null
            if (!storage.isDirect) return storage.uri
            return FileProvider.getUriForFile(
                context,
                BuildConfig.APPLICATION_ID + ".provider",
                File(URI.create(storage.uri.toString()))
            )
        }

        private fun mimeType(mission: Mission): String {
            val storage = mission.storage
            if (!storage.isInvalid) {
                val stored: String? = storage.type
                if (!stored.isNullOrEmpty() && stored != StoredFileHelper.DEFAULT_MIME) return stored
            }
            val extension = Utility.getFileExt(storage.name.orEmpty()) ?: return DEFAULT_MIME_TYPE
            return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.substring(1)) ?: DEFAULT_MIME_TYPE
        }
    }
}
