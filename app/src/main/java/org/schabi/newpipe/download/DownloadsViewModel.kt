package org.schabi.newpipe.download

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.preference.PreferenceManager
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.disposables.CompositeDisposable
import java.text.DateFormat
import java.util.Collections
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.schabi.newpipe.NewPipeDatabase
import org.schabi.newpipe.R
import org.schabi.newpipe.database.imported.ImportedFileEntity
import org.schabi.newpipe.streams.io.StoredFileHelper
import org.schabi.newpipe.util.WatchProgressHelper
import us.shandian.giga.get.DownloadMission
import us.shandian.giga.get.FinishedMission
import us.shandian.giga.get.Mission
import us.shandian.giga.service.DownloadManager
import us.shandian.giga.service.DownloadManagerService
import us.shandian.giga.service.DownloadManagerService.DownloadManagerBinder
import us.shandian.giga.util.Utility

data class DownloadsState(
    /** False until the download service has answered once. */
    val loaded: Boolean = false,
    val episodes: List<Episode> = emptyList(),
    val savedCount: Int = 0,
    val savedBytes: Long = 0,
    val anyRunning: Boolean = false,
    val anyPaused: Boolean = false,
    val anyFinished: Boolean = false
)

/**
 * Connects the downloads page to the download service. The list is rebuilt when something is added,
 * finished or removed; the progress of running downloads is refreshed separately every second.
 */
class DownloadsViewModel(application: Application) : AndroidViewModel(application) {

    private val context: Context get() = getApplication()
    private val prefs = PreferenceManager.getDefaultSharedPreferences(application)
    private val disposables = CompositeDisposable()

    private val _state = MutableStateFlow(DownloadsState())
    val state: StateFlow<DownloadsState> = _state.asStateFlow()

    private val _progress = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())
    val progress: StateFlow<Map<String, DownloadProgress>> = _progress.asStateFlow()

    /** Lengths read from the files themselves, for videos that were never played or described. */
    private val _durations = MutableStateFlow<Map<String, Long>>(emptyMap())
    val durations: StateFlow<Map<String, Long>> = _durations.asStateFlow()

    /** Deleted entries that can still be brought back. */
    private val _pendingDelete = MutableStateFlow<List<Mission>>(emptyList())
    val pendingDelete: StateFlow<List<Mission>> = _pendingDelete.asStateFlow()

    private var binder: DownloadManagerBinder? = null
    private var iterator: DownloadManager.MissionIterator? = null
    private var importedFiles: List<ImportedFileEntity> = emptyList()

    private val importedSizes = ConcurrentHashMap<String, Long>()

    /** The downloads that the current state was made from. */
    private var listed: List<Mission> = emptyList()

    private var visible = false
    private var refreshJob: Job? = null
    private var tickJob: Job? = null
    private var deleteJob: Job? = null
    private val speeds = HashMap<DownloadMission, SpeedMeter>()
    private val requestedDurations = Collections.synchronizedSet(HashSet<String>())

    val manager: DownloadManager? get() = binder?.downloadManager

    private val missionEvents = Handler.Callback { message ->
        when (message.what) {
            DownloadManagerService.MESSAGE_FINISHED, DownloadManagerService.MESSAGE_DELETED -> refresh()
            else -> refreshProgress()
        }
        true
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            val connected = service as DownloadManagerBinder
            binder = connected
            iterator = connected.downloadManager.iterator
            connected.clearDownloadNotifications()
            connected.addMissionEventListener(missionEvents)
            connected.enableNotifications(!visible)
            forgetMissingFiles()
        }

        override fun onServiceDisconnected(name: ComponentName) = Unit
    }

    init {
        context.bindService(Intent(context, DownloadManagerService::class.java), connection, Context.BIND_AUTO_CREATE)
        disposables.add(
            NewPipeDatabase.getInstance(context).importedFileDAO().getAll()
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({
                    importedFiles = it
                    refresh()
                }, { Log.w(TAG, "Could not read imported files", it) })
        )
    }

    override fun onCleared() {
        commitDelete()
        disposables.clear()
        binder?.removeMissionEventListener(missionEvents)
        binder?.enableNotifications(true)
        context.unbindService(connection)
    }

    /** The page tells when it is on screen: notifications are only needed while it is not. */
    fun setVisible(isVisible: Boolean) {
        visible = isVisible
        binder?.enableNotifications(!isVisible)
        tickJob?.cancel()
        if (isVisible) {
            refresh() // watch positions may have changed in the player
            tickJob = viewModelScope.launch {
                while (isActive) {
                    if (hasListChanged()) refresh() else refreshProgress()
                    delay(TICK_MS)
                }
            }
        }
    }

    // ------------------------------------------------------------------ list

    private fun missions(): List<Mission> {
        val source = iterator ?: return emptyList()
        source.start()
        source.end()
        return (0 until source.oldListSize).mapNotNull { source.getItem(it).mission }
    }

    /** New downloads can start while the page is open, for example after scanning a QR code on it. */
    private fun hasListChanged(): Boolean {
        val current = missions()
        return binder != null && (current.size != listed.size || current.indices.any { current[it] !== listed[it] })
    }

    /** Entries whose file was deleted outside the app are dropped once, when the page opens. */
    private fun forgetMissingFiles() {
        viewModelScope.launch {
            val gone = missions().filterIsInstance<FinishedMission>().let { finished ->
                withContext(Dispatchers.IO) { finished.filterNot { it.storage.existsAsFile() } }
            }
            gone.forEach { manager?.deleteMission(it, false) }
            refresh()
        }
    }

    fun refresh() {
        if (binder == null) return
        val current = missions()
        listed = current
        val savedUris = manager?.finishedMissionUris.orEmpty()
        val imported = importedFiles.filterNot { it.fileUri in savedUris }
        val pending = iterator?.hasValidPendingMissions() ?: booleanArrayOf(false, false)

        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val episodes = withContext(Dispatchers.IO) {
                arrangeEpisodes(current.map(::describe) + imported.map(::describe))
            }
            val saved = episodes.filter { it.active == null }
            _state.value = DownloadsState(
                loaded = true,
                episodes = episodes,
                savedCount = saved.size,
                savedBytes = saved.sumOf { it.sizeBytes },
                anyRunning = pending[0],
                anyPaused = pending[1],
                anyFinished = saved.any { it.finished != null }
            )
            refreshProgress()
            if (withContext(Dispatchers.IO) { lookUpSizes(imported) }) refresh()
        }
    }

    /** Imported files are listed without their size. Returns whether anything new was found out. */
    private fun lookUpSizes(files: List<ImportedFileEntity>): Boolean {
        var found = false
        for (file in files) {
            if (importedSizes.containsKey(file.fileUri)) continue
            importedSizes[file.fileUri] = try {
                context.contentResolver.query(Uri.parse(file.fileUri), arrayOf(OpenableColumns.SIZE), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getLong(0) else 0 } ?: 0
            } catch (e: Exception) {
                Log.w(TAG, "No size for ${file.fileUri}", e)
                0
            }
            found = found || importedSizes[file.fileUri] != 0L
        }
        return found
    }

    private fun describe(mission: Mission): Episode {
        val storage: StoredFileHelper? = mission.storage
        val name = storage?.name.orEmpty()
        val videoId = videoIdInName(name) ?: WatchProgressHelper.extractYouTubeVideoId(mission.source)
        val info = EpisodeInfo.load(context, mission.source)
        val key = storage?.takeIf { !it.isInvalid }?.uri?.toString() ?: "mission:${mission.timestamp}"
        val progressKey = videoId ?: MissionActions.playableUri(context, mission)?.toString()?.hashCode()?.toString().orEmpty()
        return Episode(
            key = key,
            title = cleanTitle(name),
            caption = info?.channel ?: if (mission is DownloadMission) context.getString(R.string.download) else savedOn(mission.timestamp),
            channel = info?.channel,
            thumbnailUrl = videoId?.let(WatchProgressHelper::thumbnailUrlForId),
            audioOnly = Utility.getFileType(mission.kind, name) == Utility.FileType.MUSIC,
            sizeBytes = mission.length,
            videoId = videoId,
            progressKey = progressKey,
            positionMs = prefs.getLong(WatchProgressHelper.PREFS_POSITION_PREFIX + progressKey, 0),
            durationMs = knownDuration(progressKey, info),
            watchedAt = prefs.getLong(WatchProgressHelper.PREFS_WATCHED_AT_PREFIX + progressKey, 0),
            mission = mission,
            imported = null
        )
    }

    private fun describe(file: ImportedFileEntity): Episode {
        val info = EpisodeInfo.load(context, file.videoId)
        val progressKey = file.videoId ?: file.fileUri.hashCode().toString()
        val channel = file.uploader?.ifBlank { null } ?: info?.channel
        return Episode(
            key = "imported:${file.uid}",
            title = cleanTitle(file.title),
            caption = channel ?: context.getString(R.string.downloads_imported),
            channel = channel,
            thumbnailUrl = file.thumbnailUrl,
            audioOnly = Utility.getFileType('?', file.fileName) == Utility.FileType.MUSIC,
            sizeBytes = importedSizes[file.fileUri] ?: 0,
            videoId = file.videoId,
            progressKey = progressKey,
            positionMs = prefs.getLong(WatchProgressHelper.PREFS_POSITION_PREFIX + progressKey, 0),
            durationMs = knownDuration(progressKey, info),
            watchedAt = prefs.getLong(WatchProgressHelper.PREFS_WATCHED_AT_PREFIX + progressKey, 0),
            mission = null,
            imported = file
        )
    }

    private fun knownDuration(progressKey: String, info: EpisodeInfo?): Long {
        val played = prefs.getLong(WatchProgressHelper.PREFS_DURATION_PREFIX + progressKey, 0)
        return if (played > 0) played else (info?.durationSeconds ?: 0) * 1000
    }

    private fun savedOn(timestamp: Long) = context.getString(
        R.string.downloads_saved_on,
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(timestamp))
    )

    /** Reads the length from the file when nothing else knows it. Called for rows on screen. */
    fun requestDuration(episode: Episode) {
        if (episode.durationMs > 0 || episode.active != null || !requestedDurations.add(episode.key)) return
        viewModelScope.launch(Dispatchers.IO) {
            val uri = episode.imported?.let { Uri.parse(it.fileUri) } ?: episode.mission?.storage?.takeIf { !it.isInvalid }?.uri ?: return@launch
            val duration = readDuration(uri)
            if (duration > 0) _durations.update { it + (episode.key to duration) }
        }
    }

    private fun readDuration(uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { retriever.setDataSource(it.fileDescriptor) } ?: return 0
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
        } catch (e: Exception) {
            Log.w(TAG, "No duration for $uri", e)
            0
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // nothing left to clean up
            }
        }
    }

    // ------------------------------------------------------------------ progress of downloads

    private fun refreshProgress() {
        val active = _state.value.episodes.mapNotNull { episode -> episode.active?.let { episode.key to it } }
        speeds.keys.retainAll(active.map { it.second }.toSet())
        _progress.value = active.associate { (key, mission) -> key to measure(mission) }
        iterator?.hasValidPendingMissions()?.let { (running, paused) ->
            _state.update { if (it.loaded) it.copy(anyRunning = running, anyPaused = paused) else it }
        }
    }

    private fun measure(mission: DownloadMission): DownloadProgress {
        val total = mission.getLength()
        val done = mission.done
        val status = when {
            mission.errCode != DownloadMission.ERROR_NOTHING || mission.isPsFailed -> DownloadStatus.FAILED
            !mission.running -> if (mission.enqueued) DownloadStatus.QUEUED else DownloadStatus.PAUSED
            mission.isPsRunning -> DownloadStatus.FINISHING
            mission.isRecovering -> DownloadStatus.RECOVERING
            else -> DownloadStatus.RUNNING
        }
        val known = !mission.unknownLength && total > 0 && (mission.isInitialized || done > 0)
        val meter = speeds.getOrPut(mission) { SpeedMeter() }
        if (status != DownloadStatus.RUNNING) meter.reset()
        return DownloadProgress(
            fraction = if (known) (done.toFloat() / total).coerceIn(0f, 1f) else null,
            doneBytes = done,
            totalBytes = total,
            bytesPerSecond = if (status == DownloadStatus.RUNNING) meter.add(done) else 0,
            status = status
        )
    }

    /** Average speed over the last few seconds. */
    private class SpeedMeter {
        private val samples = ArrayDeque<Pair<Long, Long>>()

        fun reset() = samples.clear()

        fun add(done: Long): Long {
            val now = System.currentTimeMillis()
            if (samples.isNotEmpty() && done < samples.last().second) samples.clear()
            samples.addLast(now to done)
            while (samples.size > SPEED_SAMPLES) samples.removeFirst()
            val (startTime, startDone) = samples.first()
            return if (now > startTime) (done - startDone) * 1000 / (now - startTime) else 0
        }
    }

    // ------------------------------------------------------------------ actions on downloads

    fun pause(mission: DownloadMission) = act { it.pauseMission(mission) }

    fun resume(mission: DownloadMission) = act { it.resumeMission(mission) }

    fun setQueued(mission: DownloadMission, queued: Boolean) = act { mission.setEnqueued(queued) }

    fun startAll() = act { it.startAllMissions() }

    fun pauseAll() = act { it.pauseAllMissions(false) }

    /** Starts a failed download over from what is already there. */
    fun recover(mission: DownloadMission) = act {
        mission.errObject = null
        mission.resetState(true, false, DownloadMission.ERROR_NOTHING)
        it.resumeMission(mission)
    }

    private inline fun act(action: (DownloadManager) -> Unit) {
        manager?.let(action)
        refreshProgress()
    }

    // ------------------------------------------------------------------ deleting, with undo

    /** Hides the entries at once and deletes their files a few seconds later. */
    fun delete(missions: List<Mission>) {
        commitDelete()
        if (missions.isEmpty()) return
        missions.forEach { iterator?.hide(it) }
        _pendingDelete.value = missions
        refresh()
        deleteJob = viewModelScope.launch {
            delay(UNDO_MS)
            commitDelete()
        }
    }

    fun undoDelete() {
        deleteJob?.cancel()
        _pendingDelete.value.forEach { iterator?.unHide(it) }
        _pendingDelete.value = emptyList()
        refresh()
    }

    fun commitDelete() {
        deleteJob?.cancel()
        val missions = _pendingDelete.value
        if (missions.isEmpty()) return
        _pendingDelete.value = emptyList()
        for (mission in missions) {
            iterator?.unHide(mission)
            if (mission.deleted) continue
            manager?.deleteMission(mission, true)
            if (mission is FinishedMission) {
                @Suppress("DEPRECATION")
                context.sendBroadcast(Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, mission.storage.uri))
            }
        }
        refresh()
    }

    /** Empties the list of finished downloads without touching the files. */
    fun forgetFinished() {
        manager?.forgetFinishedDownloads()
        refresh()
    }

    fun deleteAllFinished() = delete(_state.value.episodes.mapNotNull { it.finished })

    companion object {
        private const val TAG = "DownloadsViewModel"
        private const val TICK_MS = 1000L
        private const val UNDO_MS = 5000L
        private const val SPEED_SAMPLES = 6

        private val BRACKETED_ID = Regex("[\\[(]([A-Za-z0-9_\\-]{11})[\\])]")
        private val MEDIA_EXTENSIONS = setOf("mp4", "m4v", "mkv", "webm", "mov", "3gp", "avi", "mp3", "m4a", "aac", "opus", "ogg", "flac", "wav")

        /** Only ids in brackets count; a bare run of 11 letters is usually just a word. */
        fun videoIdInName(name: String): String? = BRACKETED_ID.find(name)?.groupValues?.get(1)

        /** The file name without its extension and without a video id in brackets. */
        fun cleanTitle(fileName: String): String {
            val extension = fileName.substringAfterLast('.', "").lowercase()
            val base = if (extension in MEDIA_EXTENSIONS) fileName.substringBeforeLast('.') else fileName
            return base.replace(BRACKETED_ID, "").replace('_', ' ').replace(Regex("\\s+"), " ").trim().ifEmpty { fileName }
        }
    }
}
