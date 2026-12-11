package com.example.courseproject

import android.content.Intent
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    private val authExecutor = Executors.newSingleThreadExecutor()
    private val accounts by lazy { Accounts.get(this) }
    private lateinit var usernameInput: EditText
    private lateinit var passwordInput: EditText
    private lateinit var signInButton: com.google.android.material.button.MaterialButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        clearLegacyStorage()

        val content = authCard()
        usernameInput = inputField("Логин", android.text.InputType.TYPE_CLASS_TEXT, R.drawable.ic_bochflix_profile).apply {
            setSingleLine()
            isSaveEnabled = false
            if (android.os.Build.VERSION.SDK_INT >= 26) setAutofillHints(android.view.View.AUTOFILL_HINT_USERNAME)
        }
        content.addView(usernameInput, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(26) })

        passwordInput = inputField(
            "Пароль",
            android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD,
            R.drawable.ic_bochflix_lock
        ).apply {
            setSingleLine()
            isSaveEnabled = false
            if (android.os.Build.VERSION.SDK_INT >= 26) setAutofillHints(android.view.View.AUTOFILL_HINT_PASSWORD)
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
            setOnEditorActionListener { _, action, _ ->
                if (action != android.view.inputmethod.EditorInfo.IME_ACTION_DONE || !signInButton.isEnabled) {
                    return@setOnEditorActionListener false
                }
                signIn()
                true
            }
        }
        content.addView(passwordInput, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(10) })
        content.addView(passwordVisibility(passwordInput))

        signInButton = primaryButton("Войти") { signIn() }
        content.addView(signInButton, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(4) })
        content.addView(secondaryAction("Создать аккаунт") {
            startActivity(Intent(this, RegistrationActivity::class.java))
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) })
        installScreen(authForm(content))
        restoreSession()
    }

    private fun restoreSession() {
        signInButton.isEnabled = false
        authExecutor.execute {
            val result = runCatching { accounts.restore() }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                signInButton.isEnabled = true
                if (result.getOrNull() != null) openCatalogue()
                else if (result.isFailure) MaterialAlertDialogBuilder(this)
                    .setMessage("Не удалось проверить сохранённую сессию. Проверь подключение к серверу.")
                    .setPositiveButton("Повторить") { _, _ -> restoreSession() }
                    .setNeutralButton("Загрузки") { _, _ ->
                        if (accounts.restoreOffline() != null) {
                            startActivity(Intent(this, AccountActivity::class.java))
                        } else showMessage("Нет сохранённого аккаунта. Подключитесь к серверу и войдите.")
                    }
                    .setNegativeButton("Войти вручную", null)
                    .show()
            }
        }
    }

    private fun signIn() {
        val username = usernameInput.text.toString().trim()
        val password = passwordInput.text.toString()
        if (username.isBlank() || password.isEmpty()) {
            showMessage("Введи логин и пароль.")
            return
        }

        signInButton.isEnabled = false
        signInButton.text = "Проверяем…"
        authExecutor.execute {
            val result = runCatching { accounts.login(username, password) }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                signInButton.isEnabled = true
                signInButton.text = "Войти"
                if (result.isFailure) showMessage(result.exceptionOrNull()?.message ?: "Сервер недоступен")
                else {
                    passwordInput.text.clear()
                    openCatalogue()
                }
            }
        }
    }

    private fun openCatalogue() {
        startActivity(Intent(this, CatalogueActivity::class.java))
        finish()
    }

    private fun showMessage(message: String) {
        MaterialAlertDialogBuilder(this).setMessage(message).setPositiveButton("Понятно", null).show()
    }

    private fun clearLegacyStorage() {
        deleteDatabase("users.db")
        getSharedPreferences("bochkino_session", 0).edit().clear().apply()
        getSharedPreferences("bochkino_avatars", 0).edit().clear().apply()
        java.io.File(filesDir, "avatars").listFiles()?.filter { it.isFile }?.forEach { it.delete() }
    }

    override fun onDestroy() {
        authExecutor.shutdown()
        super.onDestroy()
    }
}

internal fun AppCompatActivity.returnToSignIn() {
    startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    finish()
}
