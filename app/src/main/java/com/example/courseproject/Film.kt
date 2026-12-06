package com.example.courseproject

import android.content.Context
import com.google.gson.annotations.SerializedName
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Path
import java.io.Serializable

data class Film(
    val id: Int,
    val title: String,
    val description: String,
    val year: Int,
    val genre: String,
    val duration: String,
    val rating: Double,
    val posterUrl: String,
    val videoUrl: String,
    val creator: String,
    val license: String,
    val sourceUrl: String,
    val pnr: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null
) : Serializable {
    val downloadKey: String
        get() = if (season != null && episode != null) "${pnr ?: id}:$season:$episode" else (pnr ?: id.toString())

    fun posterResource(context: Context): Int = if (posterUrl.startsWith("http")) 0 else
        context.resources.getIdentifier(posterUrl, "drawable", context.packageName)

    fun videoResource(context: Context): Int = if (videoUrl.startsWith("http")) 0 else
        context.resources.getIdentifier(videoUrl, "raw", context.packageName)
}

internal data class Episode(val film: Film) {
    val label: String get() {
        val season = film.season ?: return film.title
        val episode = film.episode ?: return film.title
        val number = "Сезон $season, серия $episode"
        return film.episodeTitle?.takeIf { it.isNotBlank() }?.let { "$number · $it" } ?: number
    }
}

internal data class Series(val title: String, val episodes: List<Episode>)

internal fun groupSeries(films: List<Film>): List<Series> = films.groupBy { it.id }.values.map { episodes ->
    Series(episodes.first().title, episodes.sortedWith(compareBy({ it.season }, { it.episode })).map(::Episode))
}

internal data class FilmDto(
    val id: Int,
    @SerializedName("title") val title: String,
    val description: String,
    val year: Int,
    val genre: String,
    val duration: String,
    val rating: Double,
    val posterUrl: String,
    val videoUrl: String,
    val creator: String,
    val license: String,
    val sourceUrl: String,
    val pnr: String?,
    val season: Int?,
    val episode: Int?,
    val episodeTitle: String?
) {
    fun toFilm() = Film(id, title, description, year, genre, duration, rating, posterUrl, videoUrl, creator, license,
        sourceUrl, pnr, season, episode, episodeTitle)
}

internal enum class CatalogueSection(val apiValue: String, val title: String, val menuId: Int) {
    FILMS("films", "Фильмы", 1),
    SERIES("series", "Сериалы", 2)
}

internal interface BochkinoApi {
    @GET("films") fun getFilms(@Query("section") section: String): Call<List<FilmDto>>
    @GET("films/{id}") fun getFilm(@Path("id") id: Int, @Query("season") season: Int?,
                                    @Query("episode") episode: Int?): Call<FilmDto>
}

internal object FilmRepository {
    @Volatile var currentFilms: List<Film> = emptyList()
        private set

    fun localFilms(context: Context): List<Film> = currentFilms

    fun loadFilms(context: Context, section: CatalogueSection = CatalogueSection.FILMS, callback: (List<Film>, String?) -> Unit): Call<List<FilmDto>>? {
        val service = Accounts.get(context).catalogueApi
        if (service == null) {
            callback(emptyList(), "Адрес сервера не настроен.")
            return null
        }
        val fallback = if (section == CatalogueSection.FILMS) currentFilms else emptyList()
        return service.getFilms(section.apiValue).also { call ->
            call.enqueue(object : Callback<List<FilmDto>> {
                override fun onResponse(call: Call<List<FilmDto>>, response: Response<List<FilmDto>>) {
                    if (call.isCanceled) return
                    if (response.isSuccessful && response.body() != null) {
                        val films = response.body()!!.map(FilmDto::toFilm)
                        if (section == CatalogueSection.FILMS) currentFilms = films
                        callback(films, null)
                    } else callback(fallback, "Не удалось загрузить каталог.")
                }
                override fun onFailure(call: Call<List<FilmDto>>, error: Throwable) {
                    if (!call.isCanceled) callback(fallback, "Сервер недоступен. Проверьте подключение.")
                }
            })
        }
    }

    fun loadFilm(context: Context, fallback: Film, callback: (Film) -> Unit): Call<FilmDto>? {
        val service = Accounts.get(context).catalogueApi ?: return null
        return service.getFilm(fallback.id, fallback.season, fallback.episode).also { call ->
            call.enqueue(object : Callback<FilmDto> {
                override fun onResponse(call: Call<FilmDto>, response: Response<FilmDto>) {
                    callback(if (response.isSuccessful) response.body()?.toFilm() ?: fallback else fallback)
                }
                override fun onFailure(call: Call<FilmDto>, error: Throwable) = callback(fallback)
            })
        }
    }

}
