package com.example.expressivelauncher.ui.components

import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.PowerManager
import android.system.Os
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.example.expressivelauncher.data.copyLockVideo
import com.example.expressivelauncher.data.isSupportedLockVideo
import com.example.expressivelauncher.data.lockVideoCoverScale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * One optional local video for the Launcher lock screen. Never sets either of the
 * Android system wallpapers or overwrites the previous static fallback.
 */
internal object LockVideoWallpaper {
    private const val FILE_NAME = "lock_video.mp4"
    private val importLock = Mutex()

    var revision by mutableIntStateOf(0)
        private set

    private data class Poster(val path: String, val revision: Int, val image: ImageBitmap)
    private var posterCache: Poster? = null

    private fun file(context: Context) = File(context.noBackupFilesDir, FILE_NAME)

    fun selected(context: Context): File? = file(context).takeIf { it.isFile && it.length() > 0L }

    suspend fun importVideo(context: Context, uri: Uri): Boolean {
        val expected = revision
        return importLock.withLock {
            if (expected != revision) return@withLock false
            withContext(Dispatchers.IO) {
                val staged = File(context.noBackupFilesDir, "$FILE_NAME.part")
                try {
                    val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                        staged.outputStream().use { out ->
                            copyLockVideo(input, out, beforeRead = { coroutineContext.ensureActive() })
                        }
                    } == true
                    if (!copied) return@withContext false
                    val poster = readPoster(staged) ?: return@withContext false
                    withContext(Dispatchers.Main.immediate) commit@{
                        // A more recent static/video selection supersedes this pending import.
                        if (expected != revision) return@commit false
                        val destination = file(context)
                        Os.rename(staged.absolutePath, destination.absolutePath)
                        posterCache = Poster(destination.absolutePath, revision + 1, poster)
                        revision++
                        true
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    false
                } finally {
                    staged.delete()
                }
            }
        }
    }

    /** Called on the main thread with existing wallpaper mutations. */
    fun clear(context: Context): Boolean {
        val stored = file(context)
        val deleted = runCatching { !stored.exists() || stored.delete() }.getOrDefault(false)
        if (deleted) {
            posterCache = null
            revision++
        }
        return deleted
    }

    fun releaseMemory() {
        posterCache = null
    }

    suspend fun poster(file: File, expected: Int): ImageBitmap? {
        posterCache?.takeIf { it.path == file.absolutePath && it.revision == expected }?.let { return it.image }
        val bitmap = withContext(Dispatchers.IO) { readPoster(file) } ?: return null
        if (expected != revision) return null
        posterCache = Poster(file.absolutePath, expected, bitmap)
        return bitmap
    }

    private fun readPoster(file: File): ImageBitmap? = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            file.inputStream().use { retriever.setDataSource(it.fd) }
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            if (!isSupportedLockVideo(duration, width, height)) null
            else retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 540, 960)?.asImageBitmap()
        } finally {
            retriever.release()
        }
    }.getOrNull()
}

/** Release the decoder on pause, screen-off, battery saver, or whenever the wallpaper is hidden. */
@Composable
internal fun LockVideoBackdrop(file: File, revision: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var powerSignal by remember(context) { mutableIntStateOf(0) }
    val play = remember(context, lifecycle, powerSignal) {
        power != null && power.isInteractive && !power.isPowerSaveMode && ValueAnimator.areAnimatorsEnabled()
    }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                powerSignal++
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    if (play && lifecycle.isAtLeast(Lifecycle.State.RESUMED)) {
        key(file, revision) {
            AndroidView(
                factory = { LockVideoView(it, file) },
                modifier = modifier,
                onRelease = { it.close() },
            )
        }
    }
}

private class LockVideoView(context: Context, private val file: File) :
    TextureView(context), TextureView.SurfaceTextureListener {
    private var player: MediaPlayer? = null
    private var videoW = 0
    private var videoH = 0

    init {
        alpha = 0f
        isOpaque = false
        isFocusable = false
        isClickable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        surfaceTextureListener = this
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        close()
        try {
            val media = MediaPlayer().also { player = it }
            file.inputStream().use { media.setDataSource(it.fd) }
            val output = Surface(texture)
            try {
                media.setSurface(output)
            } finally {
                output.release()
            }
            media.setOnVideoSizeChangedListener { source, w, h ->
                if (source === player) {
                    videoW = w
                    videoH = h
                    crop()
                }
            }
            media.setOnPreparedListener {
                if (it === player) {
                    videoW = it.videoWidth
                    videoH = it.videoHeight
                    crop()
                    runCatching {
                        it.setVolume(0f, 0f)
                        it.isLooping = true
                        it.start()
                    }.onFailure { close() }
                }
            }
            media.setOnInfoListener { source, what, _ ->
                if (source === player && what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) alpha = 1f
                false
            }
            media.setOnErrorListener { failed, _, _ ->
                if (failed === player) close()
                true
            }
            media.prepareAsync()
        } catch (_: Exception) {
            close()
        }
    }

    private fun crop() {
        val (x, y) = lockVideoCoverScale(videoW, videoH, width, height)
        setTransform(Matrix().apply { setScale(x, y, width / 2f, height / 2f) })
    }

    fun close() {
        alpha = 0f
        val prev = player
        player = null
        runCatching { prev?.release() }
    }

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        close()
        return true
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = crop()

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {
        if (player != null && alpha == 0f) alpha = 1f
    }

    override fun onDetachedFromWindow() {
        close()
        super.onDetachedFromWindow()
    }
}
