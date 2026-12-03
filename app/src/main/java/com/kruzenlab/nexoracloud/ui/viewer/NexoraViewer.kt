package com.kruzenlab.nexoracloud.ui.viewer

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kruzenlab.nexoracloud.data.cache.ThumbnailCacheManager
import com.kruzenlab.nexoracloud.data.local.FileCategory
import com.kruzenlab.nexoracloud.data.local.IndexedFileRecord
import com.kruzenlab.nexoracloud.data.local.LabelRecord
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import com.kruzenlab.nexoracloud.tdlib.TdClient
import com.kruzenlab.nexoracloud.tdlib.TdCloud
import com.kruzenlab.nexoracloud.ui.components.categoryIcon
import com.kruzenlab.nexoracloud.ui.components.formatBytes
import com.kruzenlab.nexoracloud.ui.components.formatDurationMs
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Clean playback hook contract so integrators can optionally swap in Media3/ExoPlayer
 * without modifying [NexoraViewerOverlay]. Defaults to Android [VideoView] & [MediaPlayer].
 */
interface NexoraMediaPlaybackHook {
    @Composable
    fun VideoStage(
        file: IndexedFileRecord,
        localFile: File?,
        contentUri: Uri?,
        onOpenExternally: () -> Unit
    )

    @Composable
    fun AudioStage(
        file: IndexedFileRecord,
        localFile: File?,
        contentUri: Uri?,
        onOpenExternally: () -> Unit
    )
}

object DefaultNexoraPlaybackHook : NexoraMediaPlaybackHook {
    @Composable
    override fun VideoStage(
        file: IndexedFileRecord,
        localFile: File?,
        contentUri: Uri?,
        onOpenExternally: () -> Unit
    ) {
        var playerError by remember(file.id, localFile?.absolutePath, contentUri) { mutableStateOf<String?>(null) }
        val playUri = remember(localFile?.absolutePath, contentUri) {
            when {
                localFile != null && localFile.isFile -> Uri.fromFile(localFile)
                else -> contentUri
            }
        }

        if (playUri == null || playerError != null) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(44.dp))
                Text(
                    text = playerError ?: "Video preview requires a local file or TDLib download.",
                    color = Color.White.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center
                )
                if (playUri != null) {
                    OutlinedButton(onClick = onOpenExternally) {
                        Text("Open in External Player", color = Color.White)
                    }
                }
            }
            return
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        val controller = MediaController(ctx)
                        controller.setAnchorView(this)
                        setMediaController(controller)
                        setOnPreparedListener { mp ->
                            mp.isLooping = false
                            start()
                        }
                        setOnErrorListener { _, what, extra ->
                            playerError = "Codec/playback unavailable (code $what/$extra). Try opening externally."
                            true
                        }
                        setVideoURI(playUri)
                    }
                },
                update = { view ->
                    if (view.tag != playUri.toString()) {
                        view.tag = playUri.toString()
                        view.setVideoURI(playUri)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
            )
        }
    }

    @Composable
    override fun AudioStage(
        file: IndexedFileRecord,
        localFile: File?,
        contentUri: Uri?,
        onOpenExternally: () -> Unit
    ) {
        val context = LocalContext.current
        var isPlaying by remember(file.id) { mutableStateOf(false) }
        var isPrepared by remember(file.id) { mutableStateOf(false) }
        var positionMs by remember(file.id) { mutableLongStateOf(0L) }
        var totalMs by remember(file.id) { mutableLongStateOf(file.durationMs) }
        var audioError by remember(file.id) { mutableStateOf<String?>(null) }

        val mediaPlayer = remember(file.id, localFile?.absolutePath, contentUri) {
            val mp = MediaPlayer()
            runCatching {
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                when {
                    localFile != null && localFile.isFile -> mp.setDataSource(localFile.absolutePath)
                    contentUri != null -> mp.setDataSource(context, contentUri)
                    else -> error("No readable audio source")
                }
                mp.setOnPreparedListener { ready ->
                    isPrepared = true
                    totalMs = ready.duration.toLong().coerceAtLeast(file.durationMs)
                }
                mp.setOnCompletionListener {
                    isPlaying = false
                    positionMs = 0L
                }
                mp.setOnErrorListener { _, what, _ ->
                    audioError = "Audio playback error ($what)"
                    true
                }
                mp.prepareAsync()
            }.onFailure { err ->
                audioError = err.message ?: "Unable to prepare audio."
            }
            mp
        }

        DisposableEffect(mediaPlayer) {
            onDispose {
                runCatching {
                    if (mediaPlayer.isPlaying) mediaPlayer.stop()
                    mediaPlayer.release()
                }
            }
        }

        LaunchedEffect(isPlaying, isPrepared) {
            while (isPlaying && isPrepared) {
                runCatching { positionMs = mediaPlayer.currentPosition.toLong().coerceAtLeast(0L) }
                delay(250L)
            }
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White.copy(alpha = 0.08f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AudioFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(36.dp)
                    )
                }
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (audioError != null) {
                    Text(audioError!!, style = MaterialTheme.typography.bodySmall, color = Color(0xFFFFB4AB))
                    OutlinedButton(onClick = onOpenExternally) {
                        Text("Open Externally", color = Color.White)
                    }
                } else {
                    val safeMax = totalMs.coerceAtLeast(1L).toFloat()
                    Slider(
                        value = positionMs.toFloat().coerceIn(0f, safeMax),
                        onValueChange = { target ->
                            if (isPrepared) {
                                positionMs = target.toLong()
                                runCatching { mediaPlayer.seekTo(target.toInt()) }
                            }
                        },
                        valueRange = 0f..safeMax,
                        enabled = isPrepared
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatDurationMs(positionMs).ifEmpty { "00:00" }, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f))
                        Text(formatDurationMs(totalMs).ifEmpty { "--:--" }, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f))
                    }
                    Button(
                        onClick = {
                            if (!isPrepared) return@Button
                            if (isPlaying) {
                                runCatching { mediaPlayer.pause() }
                                isPlaying = false
                            } else {
                                runCatching { mediaPlayer.start() }
                                isPlaying = true
                            }
                        },
                        enabled = isPrepared
                    ) {
                        Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (!isPrepared) "Loading..." else if (isPlaying) "Pause" else "Play Audio")
                    }
                }
            }
        }
    }
}

data class ViewerUiState(
    val visible: Boolean = false,
    val file: IndexedFileRecord? = null,
    val siblings: List<IndexedFileRecord> = emptyList(),
    val loading: Boolean = false,
    val loadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val error: String? = null,
    val cachedFile: File? = null,
    val contentUri: Uri? = null,
    val bitmap: Bitmap? = null,
    val textPreview: String? = null,
    val sourceTitle: String = "Saved Messages",
    val labels: List<LabelRecord> = emptyList(),
    val inspectorOpen: Boolean = false,
    val noticeMessage: String? = null
)

class ViewerViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val db = LocalFileDatabase.get(application)
    private val tdCloud = TdCloud.get(application)

    private val _uiState = MutableStateFlow(ViewerUiState())
    val uiState: StateFlow<ViewerUiState> = _uiState.asStateFlow()

    @Volatile
    var playbackHook: NexoraMediaPlaybackHook = DefaultNexoraPlaybackHook

    private var loadJob: Job? = null

    fun openViewer(file: IndexedFileRecord, siblings: List<IndexedFileRecord> = listOf(file)) {
        val cleanSiblings = if (siblings.any { it.id == file.id }) siblings else listOf(file) + siblings
        _uiState.value = ViewerUiState(
            visible = true,
            file = file,
            siblings = cleanSiblings,
            loading = true,
            totalBytes = file.sizeBytes
        )
        startLoadFor(file)
    }

    fun switchFile(file: IndexedFileRecord) {
        cancelActiveDownload()
        _uiState.update {
            it.copy(
                file = file,
                loading = true,
                loadedBytes = 0L,
                totalBytes = file.sizeBytes,
                error = null,
                cachedFile = null,
                contentUri = null,
                bitmap = null,
                textPreview = null
            )
        }
        startLoadFor(file)
    }

    fun closeViewer() {
        cancelActiveDownload()
        _uiState.value = ViewerUiState(visible = false)
    }

    fun cancelLoad() {
        cancelActiveDownload()
        _uiState.update { it.copy(loading = false, error = "Preview download cancelled.") }
    }

    fun retryLoad() {
        val current = _uiState.value.file ?: return
        switchFile(current)
    }

    fun toggleInspector() {
        _uiState.update { it.copy(inspectorOpen = !it.inspectorOpen) }
    }

    fun toggleFavorite() {
        val current = _uiState.value.file ?: return
        viewModelScope.launch {
            val nowFav = withContext(Dispatchers.IO) { db.toggleFavorite(current.id, current.chatId) }
            val updated = withContext(Dispatchers.IO) { db.getFileById(current.id) } ?: current.copy(isFavorite = nowFav)
            _uiState.update { st ->
                st.copy(
                    file = updated,
                    siblings = st.siblings.map { if (it.id == updated.id) updated else it },
                    noticeMessage = if (nowFav) "Added to Favorites" else "Removed from Favorites"
                )
            }
        }
    }

    fun toggleStarred() {
        val current = _uiState.value.file ?: return
        viewModelScope.launch {
            val nowStar = withContext(Dispatchers.IO) { db.toggleStarred(current.id) }
            val updated = withContext(Dispatchers.IO) { db.getFileById(current.id) } ?: current.copy(isStarred = nowStar)
            _uiState.update { st ->
                st.copy(
                    file = updated,
                    siblings = st.siblings.map { if (it.id == updated.id) updated else it },
                    noticeMessage = if (nowStar) "Starred" else "Removed star"
                )
            }
        }
    }

    fun moveToTrash() {
        val current = _uiState.value.file ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { db.moveToTrash(current.id) }
            closeViewer()
        }
    }

    fun exportToUri(destUri: Uri) {
        val state = _uiState.value
        val file = state.file ?: return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val output = appContext.contentResolver.openOutputStream(destUri)
                        ?: error("Unable to open export destination.")
                    output.use { out ->
                        when {
                            state.cachedFile?.isFile == true -> state.cachedFile.inputStream().use { it.copyTo(out) }
                            state.contentUri != null -> {
                                val inp = appContext.contentResolver.openInputStream(state.contentUri)
                                    ?: error("Local source URI is no longer accessible.")
                                inp.use { it.copyTo(out) }
                            }
                            else -> error("Download or open the file before exporting.")
                        }
                    }
                    db.recordActivity(
                        chatId = file.chatId,
                        action = "export_file",
                        targetName = file.name,
                        detail = JSONObject().put("size_bytes", file.sizeBytes)
                    )
                }
            }.onSuccess {
                _uiState.update { it.copy(noticeMessage = "Saved copy of ${file.name}") }
            }.onFailure { err ->
                _uiState.update { it.copy(noticeMessage = err.message ?: "Export failed.") }
            }
        }
    }

    fun shareCurrent(context: Context) {
        val shareUri = resolveShareableUri(context)
        val file = _uiState.value.file ?: return
        if (shareUri == null) {
            _uiState.update { it.copy(noticeMessage = "File has no local/cached copy to share yet.") }
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = file.mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share ${file.name}"))
        }.onFailure { err ->
            _uiState.update { it.copy(noticeMessage = "Unable to open share sheet: ${err.message}") }
        }
    }

    fun openExternally(context: Context) {
        val uri = resolveShareableUri(context)
        val file = _uiState.value.file ?: return
        if (uri == null) {
            _uiState.update { it.copy(noticeMessage = "No local/cached file available.") }
            return
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, file.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            _uiState.update { it.copy(noticeMessage = "No installed app can open ${file.mimeType}.") }
        }
    }

    private fun resolveShareableUri(context: Context): Uri? {
        val state = _uiState.value
        val cached = state.cachedFile
        if (cached != null && cached.isFile) {
            return runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", cached)
            }.getOrNull()
        }
        return state.contentUri
    }

    fun clearNotice() {
        _uiState.update { it.copy(noticeMessage = null) }
    }

    private fun cancelActiveDownload() {
        loadJob?.cancel()
        loadJob = null
        val activeFile = _uiState.value.file
        if (activeFile != null && activeFile.tdFileId != 0) {
            tdCloud.cancelPreviewDownload(activeFile.tdFileId)
        }
    }

    private fun startLoadFor(file: IndexedFileRecord) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                val (sourceTitle, labels) = withContext(Dispatchers.IO) {
                    val src = db.listStorageSources().firstOrNull { it.chatId == file.chatId }?.title ?: "Saved Messages"
                    val lbls = db.getLabelsForFile(file.id)
                    src to lbls
                }
                _uiState.update { it.copy(sourceTitle = sourceTitle, labels = labels) }

                val previewDir = File(appContext.cacheDir, "nexora_preview/${file.chatId}").apply { mkdirs() }
                val safeName = file.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val sessionCacheFile = File(previewDir, "${file.id}_${file.tdMessageId}_$safeName")

                var localFile: File? = file.localPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.isFile }
                val contentUri: Uri? = file.contentUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }

                if (localFile == null && sessionCacheFile.isFile && sessionCacheFile.length() > 0L) {
                    localFile = sessionCacheFile
                }

                // If only contentUri exists and it's a video/audio or document under 64MB, check accessibility
                var uriReadable = false
                if (contentUri != null) {
                    uriReadable = withContext(Dispatchers.IO) {
                        runCatching {
                            appContext.contentResolver.openInputStream(contentUri)?.use { true } ?: false
                        }.getOrDefault(false)
                    }
                }

                if (localFile == null && !uriReadable) {
                    if (file.tdFileId != 0 && tdCloud.isNativeTdLibLinked() && TdClient.isReady) {
                        localFile = withContext(Dispatchers.IO) {
                            tdCloud.downloadPreviewToCache(
                                fileId = file.tdFileId,
                                destinationFile = sessionCacheFile,
                                expectedSizeBytes = file.sizeBytes,
                                onProgress = { done, total ->
                                    _uiState.update { st ->
                                        st.copy(loadedBytes = done, totalBytes = maxOf(total, file.sizeBytes))
                                    }
                                }
                            )
                        }
                    } else if (file.tdFileId != 0) {
                        val reason = if (!tdCloud.isNativeTdLibLinked()) {
                            "Native TDLib library is not linked in this build, and no local file copy exists."
                        } else {
                            "Sign in to Telegram in Settings/Auth to stream or preview Telegram fileId ${file.tdFileId}."
                        }
                        _uiState.update { it.copy(loading = false, error = reason) }
                        return@launch
                    } else {
                        _uiState.update {
                            it.copy(loading = false, error = "Local file is missing or SAF permission expired.")
                        }
                        return@launch
                    }
                }

                // Decode Image Bitmap or Text Preview when applicable
                val resolvedRecord = if (localFile != null) file.copy(localPath = localFile.absolutePath) else file
                var bitmap: Bitmap? = null
                var textPreview: String? = null

                withContext(Dispatchers.IO) {
                    if (resolvedRecord.category == FileCategory.IMAGE) {
                        bitmap = ThumbnailCacheManager.loadFullImage(appContext, resolvedRecord, maxDimPx = 2048)
                    } else if (isTextLikeFile(resolvedRecord)) {
                        val bytes = when {
                            localFile != null && localFile.isFile -> localFile.inputStream().use { inp ->
                                readUpTo(inp, 128 * 1024)
                            }
                            contentUri != null -> appContext.contentResolver.openInputStream(contentUri)?.use { inp ->
                                readUpTo(inp, 128 * 1024)
                            }
                            else -> null
                        }
                        if (bytes != null) {
                            textPreview = bytes.toString(Charsets.UTF_8)
                        }
                    }
                }

                _uiState.update {
                    it.copy(
                        loading = false,
                        cachedFile = localFile,
                        contentUri = if (uriReadable) contentUri else null,
                        bitmap = bitmap,
                        textPreview = textPreview,
                        error = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _uiState.update {
                    it.copy(
                        loading = false,
                        error = e.message ?: "Unable to load preview."
                    )
                }
            }
        }
    }

    private fun isTextLikeFile(file: IndexedFileRecord): Boolean {
        val m = file.mimeType.lowercase(Locale.US)
        val ext = file.name.substringAfterLast('.', "").lowercase(Locale.US)
        return m.startsWith("text/") || ext in setOf("txt", "md", "json", "xml", "csv", "log", "kt", "kts", "java", "py", "js", "ts", "html", "css", "yaml", "yml", "properties", "toml")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NexoraViewerOverlay(
    state: ViewerUiState,
    playbackHook: NexoraMediaPlaybackHook = DefaultNexoraPlaybackHook,
    onClose: () -> Unit,
    onSwitchSibling: (IndexedFileRecord) -> Unit,
    onCancelLoad: () -> Unit,
    onRetryLoad: () -> Unit,
    onToggleInspector: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleStarred: () -> Unit,
    onMoveToTrash: () -> Unit,
    onRequestExport: (IndexedFileRecord) -> Unit,
    onShare: () -> Unit,
    onOpenExternally: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val file = state.file ?: return
    val clipboard = LocalClipboardManager.current

    BackHandler(enabled = state.visible) {
        if (state.inspectorOpen) {
            onToggleInspector()
        } else {
            onClose()
        }
    }

    LaunchedEffect(state.noticeMessage) {
        val msg = state.noticeMessage
        if (!msg.isNullOrBlank()) {
            onShowMessage(msg)
        }
    }

    Surface(
        color = Color(0xFF0A0B10),
        contentColor = Color.White,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ------------------------------------------------------------ Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close Viewer", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val idx = state.siblings.indexOfFirst { it.id == file.id }
                    val posLabel = if (idx >= 0 && state.siblings.size > 1) "${idx + 1}/${state.siblings.size} · " else ""
                    Text(
                        text = "$posLabel${formatBytes(file.sizeBytes)} · ${file.timestampWib}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row {
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            if (file.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (file.isFavorite) Color(0xFFFF6B9E) else Color.White
                        )
                    }
                    IconButton(onClick = onToggleStarred) {
                        Icon(
                            if (file.isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = "Star",
                            tint = if (file.isStarred) Color(0xFFFFD166) else Color.White
                        )
                    }
                    IconButton(onClick = onToggleInspector) {
                        Icon(Icons.Rounded.Info, contentDescription = "Metadata Inspector", tint = Color.White)
                    }
                }
            }

            // ------------------------------------------------------------ Main Stage
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                when {
                    state.loading -> {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = Color.White)
                            Text("Preparing preview...", style = MaterialTheme.typography.titleSmall, color = Color.White)
                            if (state.totalBytes > 0L && state.loadedBytes > 0L) {
                                LinearProgressIndicator(
                                    progress = { (state.loadedBytes.toFloat() / state.totalBytes.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(0.7f)
                                )
                                Text(
                                    text = "${formatBytes(state.loadedBytes)} / ${formatBytes(state.totalBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.75f)
                                )
                            }
                            TextButton(onClick = onCancelLoad) {
                                Text("Cancel", color = Color(0xFFFFB4AB))
                            }
                        }
                    }

                    state.error != null -> {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = categoryIcon(file.category),
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = state.error,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.85f),
                                textAlign = TextAlign.Center
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(onClick = onRetryLoad) {
                                    Icon(Icons.Rounded.Refresh, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry", color = Color.White)
                                }
                                FilledTonalButton(onClick = onToggleInspector) {
                                    Icon(Icons.Rounded.Info, null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Inspect Metadata")
                                }
                            }
                        }
                    }

                    file.category == FileCategory.IMAGE && state.bitmap != null -> {
                        ZoomableImageStage(bitmap = state.bitmap)
                    }

                    file.category == FileCategory.VIDEO -> {
                        playbackHook.VideoStage(
                            file = file,
                            localFile = state.cachedFile,
                            contentUri = state.contentUri,
                            onOpenExternally = onOpenExternally
                        )
                    }

                    file.category == FileCategory.AUDIO -> {
                        playbackHook.AudioStage(
                            file = file,
                            localFile = state.cachedFile,
                            contentUri = state.contentUri,
                            onOpenExternally = onOpenExternally
                        )
                    }

                    state.textPreview != null -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = 0.06f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp)
                        ) {
                            Text(
                                text = state.textPreview,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = Color(0xFFE5E7EB),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(14.dp)
                            )
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = categoryIcon(file.category),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(56.dp)
                            )
                            Text(file.name, style = MaterialTheme.typography.titleMedium, color = Color.White, textAlign = TextAlign.Center)
                            Text(
                                text = "${formatBytes(file.sizeBytes)} · ${file.mimeType}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = { onRequestExport(file) }) {
                                    Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Export Copy")
                                }
                                OutlinedButton(onClick = onOpenExternally) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open App", color = Color.White)
                                }
                            }
                        }
                    }
                }
            }

            // ------------------------------------------------------------ Sibling Filmstrip
            if (state.siblings.size > 1) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp, horizontal = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.siblings, key = { "strip_${it.id}" }) { sibling ->
                        val active = sibling.id == file.id
                        FilmstripTile(
                            item = sibling,
                            active = active,
                            onClick = { if (!active) onSwitchSibling(sibling) }
                        )
                    }
                }
            }

            // ------------------------------------------------------------ Bottom Action Bar
            Surface(
                color = Color.White.copy(alpha = 0.08f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ViewerBottomAction(
                        icon = Icons.Rounded.Download,
                        label = "Export",
                        onClick = { onRequestExport(file) }
                    )
                    ViewerBottomAction(
                        icon = Icons.Rounded.Share,
                        label = "Share",
                        onClick = onShare
                    )
                    ViewerBottomAction(
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        label = "Open",
                        onClick = onOpenExternally
                    )
                    ViewerBottomAction(
                        icon = Icons.Rounded.Info,
                        label = "Details",
                        onClick = onToggleInspector
                    )
                    ViewerBottomAction(
                        icon = Icons.Rounded.DeleteOutline,
                        label = "Trash",
                        tint = Color(0xFFFFB4AB),
                        onClick = onMoveToTrash
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------ Metadata Inspector Bottom Sheet
    if (state.inspectorOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onToggleInspector,
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Metadata Inspector",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onToggleInspector) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close Inspector")
                    }
                }
                HorizontalDivider()

                InspectorField("File Name", file.name)
                InspectorField("Size", "${formatBytes(file.sizeBytes)} (${file.sizeBytes} bytes)")
                InspectorField("MIME Type & Category", "${file.mimeType} · ${file.category}")
                if (file.width > 0 && file.height > 0) {
                    InspectorField("Dimensions", "${file.width} × ${file.height} px")
                }
                if (file.durationMs > 0L) {
                    InspectorField("Duration", formatDurationMs(file.durationMs))
                }
                InspectorField("Upload / Modified (WIB)", formatWibTimestamp(file.modifiedAtMs))
                InspectorField("Imported / Indexed (WIB)", file.timestampWib)
                InspectorField("Telegram Storage Source", "${state.sourceTitle} (chatId: ${file.chatId})")
                if (file.tdMessageId != 0L || file.tdFileId != 0) {
                    InspectorField("TDLib References", "messageId=${file.tdMessageId} · fileId=${file.tdFileId}", monospace = true)
                }
                InspectorField("Virtual Folder", "/${file.folderPath.ifEmpty { "Root" }}")
                InspectorField("Origin", file.source)

                if (file.sha256.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SHA-256 Digest", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(file.sha256, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                        }
                        IconButton(onClick = {
                            clipboard.setText(AnnotatedString(file.sha256))
                            onShowMessage("Copied SHA-256 to clipboard.")
                        }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy SHA-256")
                        }
                    }
                }

                if (state.labels.isNotEmpty()) {
                    Text("Assigned Labels", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.labels.forEach { lbl ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = lbl.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ZoomableImageStage(bitmap: Bitmap) {
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(bitmap) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    }
                )
            }
            .pointerInput(bitmap) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val nextScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = nextScale
                    offset = if (nextScale <= 1.01f) Offset.Zero else offset + pan
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Zoomable image preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        )
        if (scale > 1.05f) {
            Surface(
                onClick = {
                    scale = 1f
                    offset = Offset.Zero
                },
                shape = RoundedCornerShape(10.dp),
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.ZoomOutMap, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Text("${String.format(Locale.US, "%.1f", scale)}x", style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun FilmstripTile(
    item: IndexedFileRecord,
    active: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    var thumb by remember(item.id, item.localPath, item.contentUri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(item.id, item.localPath, item.contentUri) {
        thumb = withContext(Dispatchers.IO) {
            ThumbnailCacheManager.loadOrGenerateThumbnail(
                context = context,
                db = LocalFileDatabase.get(context),
                record = item,
                maxDimPx = 128
            )
        }
    }

    Box(
        modifier = Modifier
            .size(54.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.1f))
            .border(
                width = if (active) 2.dp else 1.dp,
                color = if (active) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.25f),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (thumb != null) {
            Image(
                bitmap = thumb!!.asImageBitmap(),
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = categoryIcon(item.category),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun ViewerBottomAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
    }
}

@Composable
private fun InspectorField(label: String, value: String, monospace: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default
        )
    }
}

private fun readUpTo(input: java.io.InputStream, maxBytes: Int): ByteArray {
    val buffer = ByteArray(8192)
    val out = java.io.ByteArrayOutputStream()
    var remaining = maxBytes
    while (remaining > 0) {
        val read = input.read(buffer, 0, minOf(buffer.size, remaining))
        if (read <= 0) break
        out.write(buffer, 0, read)
        remaining -= read
    }
    return out.toByteArray()
}

private fun formatWibTimestamp(millis: Long): String {
    if (millis <= 0L) return "Unknown"
    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'WIB'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("Asia/Jakarta")
    }
    return fmt.format(Date(millis))
}
