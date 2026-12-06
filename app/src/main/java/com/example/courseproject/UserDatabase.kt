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

data class User(val id: String, val name: String, val role: String)
internal data class Credentials(val username: String, val password: String)

internal interface AccountApi {
    @POST("/auth/login") fun login(@Body data: Credentials): Call<Void>
    @POST("/auth/registration") fun register(@Body data: Credentials): Call<Void>
    @GET("mobile/profile") fun me(): Call<User>
    @POST("/auth/refresh") fun refresh(): Call<Void>
    @POST("/auth/logout") fun logout(): Call<Void>
}

internal class Accounts private constructor(context: Context) {
    private val baseUrl = (BuildConfig.BOCHKINO_API_BASE_URL.trim().trimEnd('/') + "/").toHttpUrlOrNull()
    private val cookies by lazy { SessionCookies(context, requireNotNull(baseUrl) { "Адрес сервера не настроен." }) }
    private val authLock = Any()
    private val profilePreferences = context.getSharedPreferences("bochkino_offline_profile", Context.MODE_PRIVATE)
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

    fun login(username: String, password: String) = synchronized(authLock) {
        val response = authApi.login(Credentials(username, password)).execute()
        check(response.isSuccessful) { message(response) }
        check(cookies.hasRefresh()) { "Сервер не установил cookie сессии" }
        val profile = authApi.me().execute()
        check(profile.isSuccessful) { message(profile) }
        val account = profile.body() ?: error("Сервер вернул пустой профиль")
        sessionVersion++
        user = account
        saveOfflineProfile(account)
    }

    fun register(username: String, password: String) {
        val response = authApi.register(Credentials(username, password)).execute()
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
            if (version == sessionVersion) {
                user = response.body() ?: error("Сервер вернул пустой профиль")
                saveOfflineProfile(requireNotNull(user))
            }
            user
        }
    }

    fun restoreOffline(): User? = synchronized(authLock) {
        if (baseUrl == null || !cookies.hasSession()) return null
        val json = profilePreferences.getString(baseUrl.toString(), null) ?: return null
        val saved = runCatching { com.google.gson.Gson().fromJson(json, User::class.java) }.getOrNull()
        user = saved
        saved
    }

    private fun saveOfflineProfile(account: User) {
        profilePreferences.edit().putString(requireNotNull(baseUrl).toString(), com.google.gson.Gson().toJson(account)).apply()
    }

    fun mediaCookie(url: okhttp3.HttpUrl, ownerId: String? = null): String? {
        val server = baseUrl ?: return null
        if (url.scheme != server.scheme || url.host != server.host || url.port != server.port) return null
        val activeUser = user ?: restore() ?: throw java.io.IOException("Необходимо войти в аккаунт")
        if (ownerId != null && activeUser.id != ownerId) throw java.io.IOException("Загрузка другого пользователя")
        val response = profileApi.me().execute()
        if (!response.isSuccessful) throw java.io.IOException("Не удалось проверить сессию")
        if (response.body()?.id != activeUser.id) throw java.io.IOException("Сессия пользователя изменилась")
        return cookies.accessToken()?.let { "${SessionCookies.ACCESS}=$it" }
            ?: throw java.io.IOException("Сессия истекла")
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
        baseUrl?.let { profilePreferences.edit().remove(it.toString()).apply() }
        user = null
        sessionVersion++
    }

    private fun retrofit(client: OkHttpClient): Retrofit = Retrofit.Builder()
        .baseUrl(requireNotNull(baseUrl) { "Адрес сервера не настроен." }).client(client)
        .addConverterFactory(GsonConverterFactory.create()).build()

    private fun message(response: Response<*>): String {
        val body = response.errorBody()?.use { it.string() }
        return runCatching {
            when (val detail = JSONObject(body.orEmpty()).opt("detail")) {
                is JSONObject -> detail.optString("message")
                is String -> detail
                else -> null
            }
        }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: "Ошибка запроса к серверу"
    }

    companion object {
        @Volatile private var instance: Accounts? = null

        fun get(context: Context): Accounts = instance ?: synchronized(this) {
            instance ?: Accounts(context.applicationContext).also { instance = it }
        }
    }
}
