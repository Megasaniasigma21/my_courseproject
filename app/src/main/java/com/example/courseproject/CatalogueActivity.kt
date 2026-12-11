package com.example.courseproject

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.core.view.GravityCompat
import androidx.core.view.isVisible
import androidx.drawerlayout.widget.DrawerLayout
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.navigation.NavigationView
import retrofit2.Call

class CatalogueActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_TAB = "catalogue_tab"
    }

    private lateinit var drawer: DrawerLayout
    private lateinit var navigation: NavigationView
    private lateinit var navigationHost: FrameLayout
    private lateinit var scroll: ScrollView
    private lateinit var search: EditText
    private lateinit var searchButton: ImageButton
    private lateinit var content: LinearLayout
    private var tab = BochflixTab.HOME
    private var section = CatalogueSection.FILMS
    private val loaded = mutableMapOf<CatalogueSection, List<Film>>()
    private var allFilms: List<Film> = emptyList()
    private var request: Call<List<FilmDto>>? = null
    private var loading = false
    private var error: String? = null
    private var recommendedIds: List<Int> = emptyList()
    private var heroIds: List<Int> = emptyList()
    private var recommendationFilms: List<Film> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Accounts.get(this).user == null) {
            returnToSignIn()
            return
        }
        tab = readTab(savedInstanceState?.getString(EXTRA_TAB) ?: intent.getStringExtra(EXTRA_TAB))
        section = CatalogueSection.entries.firstOrNull { it.apiValue == savedInstanceState?.getString("section") }
            ?: CatalogueSection.FILMS
        drawer = DrawerLayout(this)
        search = inputField("Поиск по названию", android.text.InputType.TYPE_CLASS_TEXT, R.drawable.ic_bochflix_search).apply {
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setText(savedInstanceState?.getString("query").orEmpty())
            isVisible = savedInstanceState?.getBoolean("searchVisible") == true
            setOnEditorActionListener { _, action, _ ->
                if (action != EditorInfo.IME_ACTION_SEARCH) return@setOnEditorActionListener false
                hideKeyboard()
                true
            }
        }
        searchButton = iconButton(R.drawable.ic_bochflix_search, "Открыть поиск") {
            if (search.isVisible) closeSearch() else openSearch()
        }
        val page = column().apply {
            isFocusableInTouchMode = true
            addView(screenHeader(R.drawable.ic_bochflix_menu, "Открыть меню разделов", searchButton) {
                drawer.openDrawer(GravityCompat.START)
            }, LinearLayout.LayoutParams(-1, dp(54)))
            addView(search, LinearLayout.LayoutParams(-1, dp(48)).apply {
                setMargins(dp(16), 0, dp(16), dp(12))
            })
            content = column().apply { setPadding(dp(16), 0, dp(16), dp(20)) }
            scroll = ScrollView(this@CatalogueActivity).apply {
                isFillViewport = true
                addView(content, FrameLayout.LayoutParams(-1, -2))
            }
            addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
            navigationHost = FrameLayout(this@CatalogueActivity)
            addView(navigationHost, LinearLayout.LayoutParams(-1, -2))
        }
        drawer.addView(page, DrawerLayout.LayoutParams(-1, -1))
        installDrawer()
        installScreen(FrameLayout(this).apply {
            addView(drawer, FrameLayout.LayoutParams(-1, -1))
        })
        updateSearchButton()
        updateBottomNavigation()
        page.requestFocus()
        search.doAfterTextChanged {
            scroll.scrollTo(0, 0)
            renderCatalog()
        }
        refreshCatalog()
        refreshRecommendations()
    }

    private fun refreshRecommendations() {
        val api = Accounts.get(this).recommendationApi ?: return
        fun update() { if (!isFinishing && !isDestroyed) renderCatalog() }
        api.forYou(RecommendationRequest()).enqueue(object : retrofit2.Callback<RecommendationResponse> {
            override fun onResponse(call: Call<RecommendationResponse>, response: retrofit2.Response<RecommendationResponse>) {
                recommendedIds = response.body()?.takeIf { it.profileType == "user" }?.ids.orEmpty()
                update()
            }
            override fun onFailure(call: Call<RecommendationResponse>, t: Throwable) = Unit
        })
        api.hero(RecommendationRequest()).enqueue(object : retrofit2.Callback<RecommendationResponse> {
            override fun onResponse(call: Call<RecommendationResponse>, response: retrofit2.Response<RecommendationResponse>) {
                heroIds = response.body()?.takeIf { it.profileType == "user" }?.ids.orEmpty()
                update()
            }
            override fun onFailure(call: Call<RecommendationResponse>, t: Throwable) = Unit
        })
        FilmRepository.loadFilms(this, CatalogueSection.SERIES) { films, problem ->
            if (problem == null) recommendationFilms = films
            update()
        }
    }

    private fun installDrawer() {
        navigation = NavigationView(this).apply {
            setBackgroundColor(BochflixColors.surface)
            itemTextColor = ColorStateList.valueOf(BochflixColors.white)
            itemIconTintList = ColorStateList.valueOf(BochflixColors.white)
            addHeaderView(column().apply {
                setPadding(dp(24), dp(20), dp(24), dp(18))
                addView(wordmark(), LinearLayout.LayoutParams(dp(104), dp(30)))
            })
            for (item in CatalogueSection.entries) {
                menu.add(1, item.menuId, item.ordinal, item.title).setIcon(R.drawable.ic_bochflix_catalog)
            }
            menu.add(2, 3, 2, "Профиль").setIcon(R.drawable.ic_bochflix_profile)
            menu.setGroupCheckable(1, true, true)
            setCheckedItem(section.menuId)
            setNavigationItemSelectedListener { item ->
                drawer.closeDrawer(GravityCompat.START)
                val next = CatalogueSection.entries.firstOrNull { it.menuId == item.itemId }
                if (next != null) showTab(BochflixTab.CATALOGUE, next)
                else openTab(BochflixTab.PROFILE)
                true
            }
        }
        drawer.addView(navigation, DrawerLayout.LayoutParams(dp(272), -1, GravityCompat.START))
        drawer.setDrawerTitle(GravityCompat.START, "Разделы каталога")
        val closeDrawer = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = drawer.closeDrawer(GravityCompat.START)
        }
        onBackPressedDispatcher.addCallback(this, closeDrawer)
        drawer.addDrawerListener(object : DrawerLayout.SimpleDrawerListener() {
            override fun onDrawerSlide(drawerView: View, slideOffset: Float) {
                closeDrawer.isEnabled = slideOffset > 0f
            }
        })
    }

    private fun updateBottomNavigation() {
        navigationHost.removeAllViews()
        navigationHost.addView(bottomNavigation(tab) { destination ->
            when (destination) {
                BochflixTab.HOME -> showTab(destination, CatalogueSection.FILMS)
                BochflixTab.CATALOGUE -> showTab(destination, section)
                BochflixTab.PROFILE -> {
                    hideKeyboard()
                    openTab(destination)
                }
            }
        })
    }

    private fun showTab(destination: BochflixTab, next: CatalogueSection) {
        if (tab == destination && section == next) return
        val changedSection = next != section
        if (changedSection) {
            request?.cancel()
            request = null
            loading = false
            error = null
            allFilms = loaded[next].orEmpty()
        }
        tab = destination
        section = next
        closeSearch()
        navigation.setCheckedItem(section.menuId)
        updateBottomNavigation()
        scroll.scrollTo(0, 0)
        if (changedSection && next !in loaded) refreshCatalog() else renderCatalog()
    }

    private fun openSearch() {
        showTab(BochflixTab.CATALOGUE, section)
        search.isVisible = true
        updateSearchButton()
        search.requestFocus()
        search.post {
            if (search.hasFocus()) getSystemService(InputMethodManager::class.java).showSoftInput(search, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun closeSearch() {
        if (!search.isVisible) return
        hideKeyboard()
        search.isVisible = false
        search.text.clear()
        updateSearchButton()
    }

    private fun hideKeyboard() {
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(search.windowToken, 0)
        search.clearFocus()
    }

    private fun updateSearchButton() {
        val description = if (search.isVisible) "Закрыть поиск" else "Открыть поиск"
        searchButton.setImageResource(if (search.isVisible) R.drawable.ic_bochflix_close else R.drawable.ic_bochflix_search)
        searchButton.contentDescription = description
        androidx.appcompat.widget.TooltipCompat.setTooltipText(searchButton, description)
    }

    private fun readTab(value: String?) =
        if (value == BochflixTab.CATALOGUE.name) BochflixTab.CATALOGUE else BochflixTab.HOME

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val destination = readTab(intent.getStringExtra(EXTRA_TAB))
        showTab(destination, if (destination == BochflixTab.HOME) CatalogueSection.FILMS else section)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(EXTRA_TAB, tab.name)
        outState.putString("section", section.apiValue)
        outState.putBoolean("searchVisible", search.isVisible)
        outState.putString("query", search.text.toString())
        super.onSaveInstanceState(outState)
    }

    private fun refreshCatalog() {
        val requestedSection = section
        request?.cancel()
        loading = true
        error = null
        renderCatalog()
        request = FilmRepository.loadFilms(this, requestedSection) { films, problem ->
            if (requestedSection != section || isFinishing || isDestroyed) return@loadFilms
            if (Accounts.get(this).user == null) {
                returnToSignIn()
                return@loadFilms
            }
            if (problem == null) loaded[requestedSection] = films
            allFilms = films
            loading = false
            error = problem
            renderCatalog()
        }
    }

    private fun renderCatalog() {
        content.removeAllViews()
        val itemsById = (allFilms + recommendationFilms).groupBy { it.id }
        val featured = heroIds.firstNotNullOfOrNull { itemsById[it]?.firstOrNull() } ?: allFilms.firstOrNull()
        if (tab == BochflixTab.HOME && featured != null) content.addView(featuredCard(featured))
        if (tab == BochflixTab.HOME) {
            val suggested = recommendedIds.mapNotNull { itemsById[it] }.map { films ->
                if (films.first().season != null) seriesEntry(Series(films.first().title, films.map(::Episode)))
                else films.first().let { film -> CatalogEntry(film, film.title, film.year.takeIf { it > 0 }?.toString()) { openFilm(film) } }
            }
            if (suggested.isNotEmpty()) {
                content.addView(label("Для вас", 23f, bold = true))
                showShelf(suggested)
            }
        }
        content.addView(sectionButtons(), LinearLayout.LayoutParams(-1, dp(44)).apply {
            topMargin = dp(12)
            bottomMargin = dp(14)
        })
        if (loading) addStatus("Загрузка каталога…")
        error?.let { problem ->
            addStatus(problem)
            content.addView(outlineButton("Повторить загрузку") { refreshCatalog() },
                LinearLayout.LayoutParams(-1, dp(48)).apply { bottomMargin = dp(16) })
        }

        val query = search.text.toString().trim()
        val entries = if (section == CatalogueSection.FILMS) {
            CatalogSearch.filter(allFilms, query) { it.title }.map { film ->
                CatalogEntry(film, film.title, film.year.takeIf { it > 0 }?.toString()) { openFilm(film) }
            }
        } else {
            CatalogSearch.filter(groupSeries(allFilms), query) { it.title }.map(::seriesEntry)
        }
        if (entries.isEmpty()) {
            if (!loading && error == null) {
                addStatus(when {
                    query.isNotEmpty() -> "По этому запросу ничего не найдено."
                    section == CatalogueSection.FILMS -> "Фильмов пока нет."
                    else -> "Сериалов пока нет."
                })
            }
        } else if (tab == BochflixTab.HOME) {
            showShelf(entries)
        } else {
            content.addView(label(if (query.isBlank()) section.title else "Результаты поиска", 23f, bold = true),
                LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
            showGrid(entries)
        }
    }

    private fun sectionButtons() = row().apply {
        for (item in CatalogueSection.entries) {
            val select = { showTab(BochflixTab.CATALOGUE, item) }
            val icon = if (item == CatalogueSection.FILMS) R.drawable.ic_bochflix_catalog else R.drawable.ic_bochflix_play
            val selected = tab == BochflixTab.CATALOGUE && item == section
            val button = if (selected) primaryButton(item.title, icon, select) else outlineButton(item.title, icon, select)
            button.isSelected = selected
            addView(button, LinearLayout.LayoutParams(0, -1, 1f).apply {
                if (item != CatalogueSection.FILMS) marginStart = dp(8)
            })
        }
    }

    private fun addStatus(message: String) {
        content.addView(label(message, 14f, BochflixColors.muted).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setPadding(0, dp(8), 0, dp(16))
        })
    }

    private fun featuredCard(film: Film): View {
        val height = (resources.configuration.screenWidthDp - 36).coerceIn(260, 440)
        return FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, dp(height))
            background = panel(BochflixColors.surfaceRaised, 18)
            clipToOutline = true
            addView(poster(film), FrameLayout.LayoutParams(-1, -1))
            addView(View(this@CatalogueActivity).apply { background = artworkShade() },
                FrameLayout.LayoutParams(-1, -1))
            addView(column().apply {
                setPadding(dp(16), dp(16), dp(16), dp(16))
                addView(label(film.title, 30f, bold = true).apply {
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                })
                addView(row().apply {
                    film.ratingText()?.let { addView(ratingBadge(it)) }
                    val metadata = listOfNotNull(film.year.takeIf { it > 0 }?.toString(), film.genre.takeIf { it.isNotBlank() })
                    if (metadata.isNotEmpty()) {
                        addView(label(metadata.joinToString("  ·  "), 13f, BochflixColors.white).apply {
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(9) })
                    }
                }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
                addView(primaryButton("Подробнее") { openFilm(film) },
                    LinearLayout.LayoutParams(-2, dp(44)).apply { topMargin = dp(13) })
            }, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        }
    }

    private fun showShelf(entries: List<CatalogEntry>) {
        val browse = { showTab(BochflixTab.CATALOGUE, CatalogueSection.FILMS) }
        content.addView(row().apply {
            addView(label("Подборка фильмов", 21f, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
            addView(iconButton(R.drawable.ic_bochflix_chevron, "Открыть каталог фильмов", browse),
                LinearLayout.LayoutParams(dp(48), dp(48)))
        })
        content.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(row().apply {
                gravity = Gravity.TOP
                for ((index, entry) in entries.take(12).withIndex()) {
                    addView(posterCard(entry, 166), LinearLayout.LayoutParams(dp(111), -2).apply {
                        if (index > 0) marginStart = dp(10)
                    })
                }
            })
        }, LinearLayout.LayoutParams(-1, -2))
    }

    private fun showGrid(entries: List<CatalogEntry>) {
        val usableWidth = resources.configuration.screenWidthDp - 32
        val columns = (usableWidth / 140).coerceIn(2, 6)
        val posterHeight = ((usableWidth - 10 * (columns - 1)) * 1.5 / columns).toInt().coerceIn(130, 300)
        for (group in entries.chunked(columns)) {
            content.addView(row().apply {
                gravity = Gravity.TOP
                for (index in 0 until columns) {
                    val card = group.getOrNull(index)?.let { posterCard(it, posterHeight) } ?: View(this@CatalogueActivity)
                    addView(card, LinearLayout.LayoutParams(0, -2, 1f).apply {
                        if (index > 0) marginStart = dp(10)
                    })
                }
            }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })
        }
    }

    private fun posterCard(entry: CatalogEntry, height: Int): View = column().apply {
        foreground = pressFeedback()
        contentDescription = listOfNotNull(entry.title, entry.subtitle).joinToString(", ")
        isFocusable = true
        setOnClickListener { entry.onOpen() }
        addView(poster(entry.film).apply {
            background = panel(BochflixColors.surfaceRaised, 12, BochflixColors.border)
            clipToOutline = true
        }, LinearLayout.LayoutParams(-1, dp(height)))
        addView(label(entry.title, 14f, bold = true).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) })
        entry.subtitle?.let {
            addView(label(it, 12f, BochflixColors.muted).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        }
    }

    private fun poster(film: Film) = ImageView(this).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        film.loadPoster(this)
    }

    private fun seriesEntry(series: Series) = CatalogEntry(
        series.episodes.first().film, series.title, "Серий: ${series.episodes.size}"
    ) {
        MaterialAlertDialogBuilder(this)
            .setTitle(series.title)
            .setItems(series.episodes.map { it.label }.toTypedArray()) { _, index -> openFilm(series.episodes[index].film) }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun openFilm(film: Film) {
        hideKeyboard()
        startActivity(Intent(this, FilmDetailActivity::class.java)
            .putExtra(FilmDetailActivity.EXTRA_FILM, film)
            .putExtra(FilmDetailActivity.EXTRA_SERIES, section == CatalogueSection.SERIES))
    }

    override fun onDestroy() {
        request?.cancel()
        super.onDestroy()
    }

    private data class CatalogEntry(val film: Film, val title: String, val subtitle: String?, val onOpen: () -> Unit)
}
