package com.example.courseproject

import com.google.gson.annotations.SerializedName
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

internal data class RecommendationRequest(val limit: Int = 12)
internal data class RecommendationResponse(val ids: List<Int>, @SerializedName("profile_type") val profileType: String)
internal data class ProgressRequest(
    @SerializedName("movie_id") val movieId: Int,
    val position: Int,
    val season: Int?,
    val episode: Int?
)
internal data class RecommendationEvent(val event: String, @SerializedName("item_id") val itemId: Int)
internal data class SavedProgress(val position: Long, val finished: Boolean)

internal interface RecommendationApi {
    @POST("recommendations/for-you") fun forYou(@Body data: RecommendationRequest): Call<RecommendationResponse>
    @POST("recommendations/hero-banners") fun hero(@Body data: RecommendationRequest): Call<RecommendationResponse>
    @POST("recommendations/events") fun event(@Body data: RecommendationEvent): Call<Void>
    @POST("user/progress") fun progress(@Body data: ProgressRequest): Call<okhttp3.ResponseBody>
    @GET("user/progress/{id}") fun savedProgress(@Path("id") id: Int, @Query("season") season: Int?, @Query("episode") episode: Int?): Call<SavedProgress>
}
