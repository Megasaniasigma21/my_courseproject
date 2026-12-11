package com.example.courseproject

import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.google.android.material.button.MaterialButton

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlayerActivity : AppCompatActivity() {
    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var retryButton: MaterialButton
    private lateinit var film: Film
    private var resumeRequest: retrofit2.Call<SavedProgress>? = null
    private var resumePending = false
    private var stopped = false
    private var pendingPositionMs = 0L
    private val resumeTimeout = Runnable { completeResume(null) }
    private val progressHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val progressTick = object : Runnable {
        override fun run() {
            saveProgress()
            progressHandler.postDelayed(this, 30_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        film = intent.readFilm() ?: run { finish(); return }
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        val frame = FrameLayout(this).apply { setBackgroundColor(android.graphics.Color.BLACK) }
        playerView = PlayerView(this).apply {
            useController = true
            controllerAutoShow = true
            keepScreenOn = true
            contentDescription = "Видеоплеер: ${film.title}"
        }
        frame.addView(playerView, FrameLayout.LayoutParams(-1, -1))
        val back = iconButton(R.drawable.ic_bochflix_back, "Назад") { finish() }.apply {
            background = panel(0xBB131315.toInt(), 12)
            foreground = pressFeedback()
        }
        frame.addView(back, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.START).apply {
            setMargins(dp(22), dp(14), 0, 0)
        })
        retryButton = primaryButton("Повторить воспроизведение") { startPlayback() }.apply {
            visibility = View.GONE
        }
        frame.addView(retryButton, FrameLayout.LayoutParams(-2, dp(52), Gravity.CENTER))
        setContentView(frame)
        loadSavedProgress()
        progressHandler.postDelayed(progressTick, 30_000)
    }

    private fun loadSavedProgress() {
        if (intent.getStringExtra("offline_download_id") != null) {
            startPlayback()
            return
        }
        val api = Accounts.get(this).recommendationApi
        if (api == null) { startPlayback(); return }
        resumePending = true
        progressHandler.postDelayed(resumeTimeout, 5_000)
        resumeRequest = api.savedProgress(film.id, film.season, film.episode).also { call ->
            call.enqueue(object : retrofit2.Callback<SavedProgress> {
                override fun onResponse(call: retrofit2.Call<SavedProgress>, response: retrofit2.Response<SavedProgress>) {
                    completeResume(if (response.isSuccessful) response.body() else null)
                }
                override fun onFailure(call: retrofit2.Call<SavedProgress>, t: Throwable) { completeResume(null) }
            })
        }
    }

    private fun completeResume(saved: SavedProgress?) {
        if (!resumePending) return
        resumePending = false
        progressHandler.removeCallbacks(resumeTimeout)
        resumeRequest?.cancel()
        resumeRequest = null
        pendingPositionMs = if (saved != null && !saved.finished) saved.position.coerceAtLeast(0).coerceAtMost(86_400) * 1000 else 0
        if (!stopped && !isFinishing && !isDestroyed) startPlayback()
    }

    private fun saveProgress() {
        val instance = player ?: return
        val position = (instance.currentPosition / 1000).toInt()
        if (position <= 0 || intent.getStringExtra("offline_download_id") != null) return
        Accounts.get(this).recommendationApi?.progress(ProgressRequest(film.id, position, film.season, film.episode))
            ?.enqueue(object : retrofit2.Callback<okhttp3.ResponseBody> {
                override fun onResponse(call: retrofit2.Call<okhttp3.ResponseBody>, response: retrofit2.Response<okhttp3.ResponseBody>) { response.body()?.close() }
                override fun onFailure(call: retrofit2.Call<okhttp3.ResponseBody>, t: Throwable) = Unit
            })
    }

    private fun startPlayback() {
        retryButton.visibility = View.GONE
        if (player != null) pendingPositionMs = player?.currentPosition ?: pendingPositionMs
        player?.release()
        val offlineId = intent.getStringExtra("offline_download_id")
        val owner = Accounts.get(this).user
        if (offlineId != null && (owner == null || !offlineId.startsWith(OfflineDownloads.ownerPrefix(owner.id)))) {
            finish()
            return
        }
        val mediaFactory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(this)
            .setDataSourceFactory(if (offlineId != null) OfflineDownloads.offlineFactory(this) else OfflineDownloads.networkFactory(this))
        val media = ExoPlayer.Builder(this).setMediaSourceFactory(mediaFactory).build().also { instance ->
            player = instance
            playerView.player = instance
            instance.addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    retryButton.visibility = View.VISIBLE
                }
            })
        }
        val uri = if (film.videoUrl.startsWith("http")) Uri.parse(film.videoUrl) else {
            val resource = film.videoResource(this)
            Uri.parse("android.resource://$packageName/$resource")
        }
        val item = MediaItem.Builder().setUri(uri).apply {
            if (offlineId != null) setCustomCacheKey(offlineId)
        }.build()
        media.setMediaItem(item)
        if (pendingPositionMs > 0) media.seekTo(pendingPositionMs)
        media.prepare()
        media.playWhenReady = true
    }

    override fun onStop() {
        stopped = true
        saveProgress()
        player?.pause()
        super.onStop()
    }

    override fun onStart() {
        super.onStart()
        stopped = false
        if (!resumePending && player == null && ::film.isInitialized) startPlayback()
    }

    override fun onDestroy() {
        resumePending = false
        resumeRequest?.cancel()
        progressHandler.removeCallbacks(resumeTimeout)
        progressHandler.removeCallbacks(progressTick)
        if (::playerView.isInitialized) playerView.player = null
        player?.release()
        player = null
        super.onDestroy()
    }
}
