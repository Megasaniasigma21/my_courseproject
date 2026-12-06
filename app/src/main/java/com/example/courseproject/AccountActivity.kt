package com.example.courseproject

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.content.Intent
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
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(40), dp(24), dp(24))
            setBackgroundColor(BochkinoColors.background)
        }
        page.addView(secondaryAction("‹ Назад") { finish() })
        page.addView(label("Аккаунт", 26f, BochkinoColors.white, bold = true))
        page.addView(label(user.name, 22f, BochkinoColors.white))
        page.addView(label("Скачанные фильмы", 20f, BochkinoColors.white, bold = true).apply {
            setPadding(0, dp(24), 0, dp(8))
        })
        downloadsList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(downloadsList)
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
        page.addView(signOut)
        installScreen(ScrollView(this).apply { addView(page) })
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
                    downloadsList.addView(label("Не удалось открыть список загрузок", 14f, BochkinoColors.muted))
                } else if (downloads.isEmpty()) {
                    downloadsList.addView(label("Пока нет загруженных фильмов", 14f, BochkinoColors.muted))
                } else downloads.forEach { addDownload(it) }
            }
        }
    }

    private fun addDownload(download: Download) {
        val film = OfflineDownloads.film(download) ?: return
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, dp(10))
        }
        card.addView(label(film.title, 17f, BochkinoColors.white, bold = true))
        val status = when (download.state) {
            Download.STATE_COMPLETED -> "Скачан"
            Download.STATE_FAILED -> "Ошибка загрузки"
            Download.STATE_DOWNLOADING -> if (download.percentDownloaded >= 0)
                "Загружено ${download.percentDownloaded.toInt()}%" else "Загрузка…"
            Download.STATE_REMOVING -> "Удаление…"
            Download.STATE_STOPPED -> "Приостановлен"
            else -> "Ожидает загрузки"
        }
        card.addView(label(status, 14f, BochkinoColors.muted))
        if (download.state == Download.STATE_COMPLETED) {
            card.addView(primaryButton("▶ Смотреть офлайн") {
                startActivity(Intent(this, PlayerActivity::class.java)
                    .putExtra(FilmDetailActivity.EXTRA_FILM, film)
                    .putExtra("offline_download_id", download.request.id))
            })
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
        downloadsList.addView(card)
    }

    override fun onDestroy() {
        handler.removeCallbacks(refreshDownloads)
        listExecutor.shutdown()
        authExecutor.shutdown()
        super.onDestroy()
    }
}
