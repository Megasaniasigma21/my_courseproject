package com.example.courseproject

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.content.Intent
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ScrollView
import androidx.media3.exoplayer.offline.Download
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.concurrent.Executors

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class AccountActivity : AppCompatActivity() {
    private val listExecutor = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var downloadsList: LinearLayout
    private var updateInProgress = false
    private val refreshDownloads = object : Runnable {
        override fun run() {
            if (!isFinishing && !isDestroyed) {
                loadDownloads()
                handler.postDelayed(this, 2000)
            }
        }
    }
    private val authExecutor = Executors.newSingleThreadExecutor()
    private val accounts by lazy { Accounts.get(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val user = accounts.user ?: run {
            returnToSignIn()
            return
        }
        val page = column().apply { setPadding(dp(16), dp(6), dp(16), dp(24)) }
        val identity = column().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            background = panel(BochflixColors.surface, 22, BochflixColors.border)
            setPadding(dp(18), dp(20), dp(18), dp(18))
            addView(wordmark(id = true), LinearLayout.LayoutParams(dp(140), dp(37)))
            val initials = user.name.take(2).uppercase()
            addView(label(initials, 24f, BochflixColors.amber, bold = true).apply {
                gravity = Gravity.CENTER
                background = panel(0xFF2C2116.toInt(), 36, 0xFF795C3A.toInt())
                importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(68), dp(68)).apply { topMargin = dp(18) })
            addView(label(user.name, 22f, bold = true).apply {
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        }
        page.addView(identity)
        val signOut = primaryButton("Выйти из аккаунта") {}
        signOut.setOnClickListener {
            signOut.isEnabled = false
            authExecutor.execute {
                val result = runCatching { accounts.logout() }
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (result.isSuccess) returnToSignIn()
                    else {
                        signOut.isEnabled = true
                        MaterialAlertDialogBuilder(this)
                            .setMessage("Не удалось завершить сессию. Проверь подключение к серверу и повтори выход.")
                            .setPositiveButton("Понятно", null)
                            .show()
                    }
                }
            }
        }
        identity.addView(signOut, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(18) })

        page.addView(label("Загрузки", 22f, bold = true), LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(23)
            bottomMargin = dp(10)
        })
        downloadsList = column()
        page.addView(downloadsList)
        installScreen(column().apply {
            addView(screenHeader(R.drawable.ic_bochflix_back, "Назад") { finish() },
                LinearLayout.LayoutParams(-1, dp(54)))
            addView(ScrollView(this@AccountActivity).apply {
                addView(page, FrameLayout.LayoutParams(-1, -2))
            }, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(bottomNavigation(BochflixTab.PROFILE) { if (it != BochflixTab.PROFILE) openTab(it) })
        })
    }

    override fun onResume() {
        super.onResume()
        if (accounts.user != null) {
            runCatching { androidx.media3.exoplayer.offline.DownloadService.start(this, FilmDownloadService::class.java) }
        }
        handler.post(refreshDownloads)
    }

    override fun onPause() {
        handler.removeCallbacks(refreshDownloads)
        super.onPause()
    }

    private fun loadDownloads() {
        if (updateInProgress) return
        val ownerId = accounts.user?.id ?: return
        updateInProgress = true
        val manager = OfflineDownloads.manager(this)
        val current = manager.currentDownloads.associateBy { it.request.id }
        listExecutor.execute {
            val result = runCatching {
                val found = mutableListOf<Download>()
                manager.downloadIndex.getDownloads().use { cursor ->
                    while (cursor.moveToNext()) {
                        val download = current[cursor.download.request.id] ?: cursor.download
                        if (download.request.id.startsWith(OfflineDownloads.ownerPrefix(ownerId))) found.add(download)
                    }
                }
                found
            }
            runOnUiThread {
                updateInProgress = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                downloadsList.removeAllViews()
                val downloads = result.getOrNull()
                if (downloads == null) {
                    downloadsList.addView(label("Не удалось открыть список загрузок", 14f, BochflixColors.muted))
                } else if (downloads.isEmpty()) {
                    downloadsList.addView(label("Пока нет загруженных фильмов", 14f, BochflixColors.muted))
                } else downloads.forEach { addDownload(it) }
            }
        }
    }

    private fun addDownload(download: Download) {
        val film = OfflineDownloads.film(download) ?: return
        val card = column().apply {
            background = panel(BochflixColors.surface, 16, BochflixColors.border)
            setPadding(dp(12), dp(12), dp(12), dp(5))
        }
        val status = when (download.state) {
            Download.STATE_COMPLETED -> "Скачан"
            Download.STATE_FAILED -> "Ошибка загрузки"
            Download.STATE_DOWNLOADING -> if (download.percentDownloaded >= 0)
                "Загружено ${download.percentDownloaded.toInt()}%" else "Загрузка…"
            Download.STATE_REMOVING -> "Удаление…"
            Download.STATE_STOPPED -> "Приостановлен"
            else -> "Ожидает загрузки"
        }
        card.addView(row().apply {
            addView(ImageView(this@AccountActivity).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = panel(BochflixColors.surfaceRaised, 8)
                clipToOutline = true
                film.loadPoster(this)
            }, LinearLayout.LayoutParams(dp(52), dp(76)))
            addView(column().apply {
                addView(label(film.title, 16f, bold = true))
                addView(label(status, 13f, BochflixColors.muted),
                    LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(12) })
        })
        if (download.state == Download.STATE_COMPLETED) {
            card.addView(primaryButton("Смотреть офлайн", R.drawable.ic_bochflix_play) {
                startActivity(Intent(this, PlayerActivity::class.java)
                    .putExtra(FilmDetailActivity.EXTRA_FILM, film)
                    .putExtra("offline_download_id", download.request.id))
            }, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(10) })
        }
        if (download.state == Download.STATE_FAILED || download.state == Download.STATE_STOPPED) {
            card.addView(secondaryAction("Повторить загрузку") {
                OfflineDownloads.start(this, film, requireNotNull(accounts.user).id)
            })
        }
        card.addView(secondaryAction(if (download.state == Download.STATE_COMPLETED) "Удалить" else "Отменить и удалить") {
            OfflineDownloads.remove(this, download)
            loadDownloads()
        })
        downloadsList.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
    }

    override fun onDestroy() {
        handler.removeCallbacks(refreshDownloads)
        listExecutor.shutdown()
        authExecutor.shutdown()
        super.onDestroy()
    }
}
