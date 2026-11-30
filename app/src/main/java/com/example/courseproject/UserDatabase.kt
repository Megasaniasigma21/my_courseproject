package com.example.courseproject

import android.content.Context
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

data class User(val id: Long, val name: String, val email: String)
internal data class Credentials(val email: String, val password: String)
internal data class NewAccount(val name: String, val email: String, val password: String)
internal data class LoginResult(val user: User)

internal interface AccountApi {
    @POST("auth/login") fun login(@Body data: Credentials): Call<LoginResult>
    @POST("auth/register") fun register(@Body data: NewAccount): Call<Map<String, String>>
    @GET("auth/me") fun me(): Call<User>
    @POST("auth/refresh") fun refresh(): Call<Void>
    @POST("auth/logout") fun logout(): Call<Void>
}

internal class Accounts private constructor(context: Context) {
    private val baseUrl = (BuildConfig.BOCHKINO_API_BASE_URL.trim().trimEnd('/') + "/").toHttpUrlOrNull()
    private val cookies by lazy { SessionCookies(context, requireNotNull(baseUrl) { "Адрес сервера не настроен." }) }
    private val authLock = Any()
    @Volatile private var sessionVersion = 0L
    @Volatile var user: User? = null
        private set

    private val transport by lazy {
        OkHttpClient.Builder().cookieJar(cookies).followRedirects(false)
            .retryOnConnectionFailure(false).build()
    }
    private val authApi by lazy { retrofit(transport).create(AccountApi::class.java) }
    private val authenticatedApi by lazy {
        retrofit(transport.newBuilder().addInterceptor(::refreshOnUnauthorized).build())
    }
    private val profileApi by lazy { authenticatedApi.create(AccountApi::class.java) }
    val catalogueApi: BochkinoApi? by lazy { baseUrl?.let { authenticatedApi.create(BochkinoApi::class.java) } }

    fun login(email: String, password: String) = synchronized(authLock) {
        val response = authApi.login(Credentials(email, password)).execute()
        check(response.isSuccessful) { message(response) }
        val account = response.body()?.user ?: error("Сервер вернул пустой профиль")
        check(cookies.hasRefresh()) { "Сервер не установил cookie сессии" }
        sessionVersion++
        user = account
    }

    fun register(name: String, email: String, password: String) {
        val response = authApi.register(NewAccount(name, email, password)).execute()
        check(response.isSuccessful) { message(response) }
    }

    fun restore(): User? {
        if (baseUrl == null || !cookies.hasSession()) return null
        val version = sessionVersion
        val response = profileApi.me().execute()
        if (!response.isSuccessful) {
            val error = message(response)
            if (response.code() == 401 && !cookies.hasSession()) return null
            throw IllegalStateException(error)
        }
        return synchronized(authLock) {
            if (version == sessionVersion) user = response.body() ?: error("Сервер вернул пустой профиль")
            user
        }
    }

    fun logout() = synchronized(authLock) {
        if (cookies.hasSession()) {
            val response = authApi.logout().execute()
            check(response.isSuccessful) { message(response) }
        }
        clearSession()
    }

    private fun refreshOnUnauthorized(chain: Interceptor.Chain): okhttp3.Response {
        val request = chain.request()
        val originalVersion = sessionVersion
        val originalToken = cookies.accessToken()
        val response = chain.proceed(request)
        if (response.code != 401) return response

        val refreshed = try {
            synchronized(authLock) {
                if (originalVersion != sessionVersion) false else refreshAccess(originalToken)
            }
        } catch (error: java.io.IOException) {
            response.close()
            throw error
        }
        if (!refreshed) return response

        response.close()
        val retryToken = cookies.accessToken()
        val retry = chain.proceed(request)
        if (retry.code == 401) synchronized(authLock) {
            if (originalVersion == sessionVersion && retryToken == cookies.accessToken()) clearSession()
        }
        return retry
    }

    private fun refreshAccess(originalToken: String?): Boolean {
        val currentToken = cookies.accessToken()
        if (currentToken != null && currentToken != originalToken) return true
        if (!cookies.hasRefresh()) {
            clearSession()
            return false
        }
        val response = authApi.refresh().execute()
        response.errorBody()?.close()
        if (response.code() == 401) clearSession()
        if (!response.isSuccessful && response.code() != 401) throw java.io.IOException("Не удалось обновить сессию")
        return response.isSuccessful && cookies.accessToken() != null
    }

    private fun clearSession() {
        cookies.clear()
        user = null
        sessionVersion++
    }

    private fun retrofit(client: OkHttpClient): Retrofit = Retrofit.Builder()
        .baseUrl(requireNotNull(baseUrl) { "Адрес сервера не настроен." }).client(client)
        .addConverterFactory(GsonConverterFactory.create()).build()

    private fun message(response: Response<*>): String {
        val body = response.errorBody()?.use { it.string() }
        return runCatching { JSONObject(body.orEmpty()).optString("detail") }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: "Ошибка запроса к серверу"
    }

    companion object {
        @Volatile private var instance: Accounts? = null

        fun get(context: Context): Accounts = instance ?: synchronized(this) {
            instance ?: Accounts(context.applicationContext).also { instance = it }
        }
    }
}
