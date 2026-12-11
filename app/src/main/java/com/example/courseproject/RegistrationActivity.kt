package com.example.courseproject

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.concurrent.Executors

class RegistrationActivity : AppCompatActivity() {
    private val registerExecutor = Executors.newSingleThreadExecutor()
    private lateinit var usernameInput: EditText
    private lateinit var passwordInput: EditText
    private lateinit var registerButton: com.google.android.material.button.MaterialButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = authCard()
        content.addView(label("Создать аккаунт", 20f, bold = true).apply {
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(22) })

        usernameInput = inputField("Логин", android.text.InputType.TYPE_CLASS_TEXT, R.drawable.ic_bochflix_profile).apply {
            setSingleLine()
            isSaveEnabled = false
            if (android.os.Build.VERSION.SDK_INT >= 26) setAutofillHints("newUsername")
        }
        content.addView(usernameInput, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(20) })
        passwordInput = inputField(
            "Пароль (от 8 символов)",
            android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD,
            R.drawable.ic_bochflix_lock
        ).apply {
            setSingleLine()
            isSaveEnabled = false
            if (android.os.Build.VERSION.SDK_INT >= 26) setAutofillHints("newPassword")
        }
        content.addView(passwordInput, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(10) })
        content.addView(passwordVisibility(passwordInput))

        registerButton = primaryButton("Зарегистрироваться") { register() }
        content.addView(registerButton, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(4) })
        content.addView(secondaryAction("Вернуться ко входу") { finish() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) })
        installScreen(authForm(content))
    }

    private fun register() {
        val username = java.text.Normalizer.normalize(usernameInput.text.toString().trim(), java.text.Normalizer.Form.NFKC)
        val password = passwordInput.text.toString()
        when {
            username.isBlank() || password.isEmpty() -> return showMessage("Заполни все поля.")
            username.codePointCount(0, username.length) !in 3..32 -> return showMessage("Логин должен содержать от 3 до 32 символов.")
            password.codePointCount(0, password.length) !in 8..128 -> return showMessage("Пароль должен содержать от 8 до 128 символов.")
        }

        registerButton.isEnabled = false
        registerButton.text = "Создаём аккаунт…"
        registerExecutor.execute {
            val result = runCatching { Accounts.get(this).register(username, password) }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                registerButton.isEnabled = true
                registerButton.text = "Зарегистрироваться"
                if (result.isSuccess) {
                    MaterialAlertDialogBuilder(this)
                        .setMessage("Аккаунт создан. Теперь войди в BOCHFLIX.")
                        .setPositiveButton("Ко входу") { _, _ ->
                            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
                            finish()
                        }
                        .show()
                } else showMessage(result.exceptionOrNull()?.message ?: "Сервер недоступен")
            }
        }
    }

    private fun showMessage(message: String) {
        MaterialAlertDialogBuilder(this).setMessage(message).setPositiveButton("Понятно", null).show()
    }

    override fun onDestroy() {
        registerExecutor.shutdown()
        super.onDestroy()
    }
}
