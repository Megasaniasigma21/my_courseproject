package com.example.courseproject

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class SessionCookies(context: Context, private val server: HttpUrl) : CookieJar {
    private val preferences = context.getSharedPreferences("bochkino_auth_cookies", Context.MODE_PRIVATE)
    private val entry = server.toString()
    private val stored = restore().associateBy { it.name }.toMutableMap()

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> = if (sameServer(url)) {
        stored.values.filter { it.expiresAt > System.currentTimeMillis() && it.matches(url) }
    } else emptyList()

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (!sameServer(url)) return
        val sessionCookies = cookies.filter(::isSessionCookie)
        if (sessionCookies.isEmpty()) return
        for (cookie in sessionCookies) {
            if (cookie.expiresAt <= System.currentTimeMillis()) stored.remove(cookie.name)
            else stored[cookie.name] = cookie
        }
        persist()
    }

    @Synchronized
    fun accessToken(): String? = token(ACCESS)

    @Synchronized
    fun hasRefresh(): Boolean = token(REFRESH) != null

    @Synchronized
    fun hasSession(): Boolean = token(ACCESS) != null || token(REFRESH) != null

    @Synchronized
    fun clear() {
        stored.clear()
        persist()
    }

    private fun token(name: String): String? = stored[name]
        ?.takeIf { it.expiresAt > System.currentTimeMillis() }?.value

    private fun sameServer(url: HttpUrl): Boolean =
        url.scheme == server.scheme && url.host == server.host && url.port == server.port

    private fun isSessionCookie(cookie: Cookie): Boolean = (cookie.name == ACCESS || cookie.name == REFRESH) &&
        cookie.hostOnly && cookie.domain == server.host && cookie.httpOnly && cookie.persistent &&
        cookie.secure == server.isHttps

    private fun restore(): List<Cookie> {
        val encrypted = preferences.getString(entry, null) ?: return emptyList()
        return runCatching {
            val bytes = Base64.decode(encrypted, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, IV_SIZE)))
            cipher.updateAAD(entry.toByteArray())
            cipher.doFinal(bytes.copyOfRange(IV_SIZE, bytes.size)).decodeToString().lineSequence()
                .mapNotNull { Cookie.parse(server, it) }
                .filter { isSessionCookie(it) && it.expiresAt > System.currentTimeMillis() }
                .toList()
        }.getOrElse {
            preferences.edit().remove(entry).commit()
            emptyList()
        }
    }

    private fun persist() {
        val value = if (stored.isEmpty()) null else runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            cipher.updateAAD(entry.toByteArray())
            val data = stored.values.joinToString("\n").toByteArray()
            Base64.encodeToString(cipher.iv + cipher.doFinal(data), Base64.NO_WRAP)
        }.getOrNull()
        if (value == null) preferences.edit().remove(entry).commit()
        else preferences.edit().putString(entry, value).commit()
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
                init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build())
                generateKey()
            }
    }

    companion object {
        const val ACCESS = "access_token"
        private const val REFRESH = "refresh_token"
        private const val KEY_ALIAS = "bochkino_auth_cookies"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_SIZE = 12
    }
}
