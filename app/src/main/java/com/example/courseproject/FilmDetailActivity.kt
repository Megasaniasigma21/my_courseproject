package com.example.courseproject

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import retrofit2.Call

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class FilmDetailActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_FILM = "film"
        const val EXTRA_SERIES = "series"
    }

    private lateinit var content: LinearLayout
    private var request: Call<FilmDto>? = null
    private val detailHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var detailEvent: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Accounts.get(this).user == null) {
            returnToSignIn()
            return
        }
        val film = intent.readFilm() ?: run { finish(); return }
        detailEvent = Runnable {
            Accounts.get(this).recommendationApi?.event(RecommendationEvent("DETAIL_VIEW", film.id))
                ?.enqueue(object : retrofit2.Callback<Void> {
                    override fun onResponse(call: Call<Void>, response: retrofit2.Response<Void>) = Unit
                    override fun onFailure(call: Call<Void>, t: Throwable) = Unit
                })
        }.also { detailHandler.postDelayed(it, 5_000) }
        content = column().apply { setPadding(0, 0, 0, dp(22)) }
        val root = column().apply {
            addView(screenHeader(R.drawable.ic_bochflix_back, "Назад") { finish() },
                LinearLayout.LayoutParams(-1, dp(54)))
            addView(ScrollView(this@FilmDetailActivity).apply {
                addView(content, FrameLayout.LayoutParams(-1, -2))
            }, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(bottomNavigation(null, ::openTab))
        }
        installScreen(root)
        renderFilm(film)
        request = FilmRepository.loadFilm(this, film) { refreshed ->
            if (!isFinishing && !isDestroyed) {
                if (Accounts.get(this).user == null) returnToSignIn()
                else if (film != refreshed) renderFilm(refreshed)
            }
        }
    }

    override fun onStop() {
        detailEvent?.let(detailHandler::removeCallbacks)
        super.onStop()
    }

    private fun renderFilm(film: Film) {
        content.removeAllViews()
        val height = (resources.configuration.screenWidthDp - 20).coerceIn(280, 450)
        content.addView(artwork(film), LinearLayout.LayoutParams(-1, dp(height)).apply {
            setMargins(dp(10), 0, dp(10), 0)
        })
        content.addView(column().apply {
            setPadding(dp(16), 0, dp(16), 0)
            if (film.videoUrl.isNotBlank()) {
                addView(playbackActions(film), LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(4) })
            }
            addView(metadata(film), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
            if (film.description.isNotBlank()) {
                addView(description(film), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(15) })
            }
            if (film.sourceUrl.isNotBlank()) {
                addView(label("Видео и права", 16f, bold = true),
                    LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(20) })
                addView(label(listOf(film.creator, film.license).filter(String::isNotBlank).joinToString(" · "),
                    13f, BochflixColors.muted), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) })
                addView(secondaryAction("Открыть источник ↗") {
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(film.sourceUrl))) }
                }.apply { gravity = Gravity.CENTER_VERTICAL or Gravity.START })
            }
        })
    }

    private fun artwork(film: Film) = FrameLayout(this).apply {
        background = panel(BochflixColors.surfaceRaised, 16)
        clipToOutline = true
        addView(ImageView(this@FilmDetailActivity).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            film.loadPoster(this)
        }, FrameLayout.LayoutParams(-1, -1))
        addView(View(this@FilmDetailActivity).apply { background = artworkShade() },
            FrameLayout.LayoutParams(-1, -1))
        addView(column().apply {
            setPadding(dp(12), dp(12), dp(12), dp(14))
            addView(label(film.title, 33f, bold = true))
            if (film.episode != null) {
                addView(label(Episode(film).label, 14f, BochflixColors.white),
                    LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) })
            }
        }, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
    }

    private fun playbackActions(film: Film) = row().apply {
        addView(primaryButton("Смотреть", R.drawable.ic_bochflix_play) {
            startActivity(Intent(this@FilmDetailActivity, PlayerActivity::class.java).putExtra(EXTRA_FILM, film))
        }, LinearLayout.LayoutParams(0, -1, 1f))
        if (film.videoUrl.startsWith("http")) {
            addView(iconButton(R.drawable.ic_bochflix_download, "Скачать для офлайн-просмотра") {
                downloadFilm(film)
            }.apply {
                background = panel(BochflixColors.surface, 12, BochflixColors.border)
                foreground = pressFeedback()
            }, LinearLayout.LayoutParams(dp(50), -1).apply { marginStart = dp(8) })
        }
    }

    private fun metadata(film: Film) = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        val values = listOfNotNull(
            film.year.takeIf { it > 0 }?.toString(),
            film.duration.takeIf { it.isNotBlank() },
            film.genre.takeIf { it.isNotBlank() }
        )
        addView(row().apply {
            film.ratingText()?.let {
                addView(ratingBadge(it), LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })
            }
            values.forEach { value ->
                addView(label(value, 12f, bold = true).apply {
                    background = panel(BochflixColors.surfaceRaised, 7)
                    setPadding(dp(9), dp(6), dp(9), dp(6))
                }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })
            }
        })
        visibility = if (film.ratingText() == null && values.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun description(film: Film) = column().apply {
        background = panel(BochflixColors.surface, 16, BochflixColors.border)
        setPadding(dp(15), dp(15), dp(15), dp(16))
        addView(label(if (intent.getBooleanExtra(EXTRA_SERIES, false)) "О сериале" else "Описание", 18f, bold = true))
        addView(label(film.description, 15f, BochflixColors.muted).apply {
            setLineSpacing(dp(4).toFloat(), 1f)
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) })
    }

    private fun downloadFilm(film: Film) {
        val user = Accounts.get(this).user ?: return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
        }
        runCatching { OfflineDownloads.start(this, film, user.id) }
            .onSuccess { Toast.makeText(this, "Фильм добавлен в загрузки", Toast.LENGTH_SHORT).show() }
            .onFailure { Toast.makeText(this, "Не удалось начать загрузку", Toast.LENGTH_LONG).show() }
    }

    override fun onDestroy() {
        request?.cancel()
        super.onDestroy()
    }
}

internal fun Intent.readFilm(): Film? = if (Build.VERSION.SDK_INT >= 33) {
    getSerializableExtra(FilmDetailActivity.EXTRA_FILM, Film::class.java)
} else {
    @Suppress("DEPRECATION")
    getSerializableExtra(FilmDetailActivity.EXTRA_FILM) as? Film
}
