package com.example.courseproject

import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.concurrent.Executors

class AccountActivity : AppCompatActivity() {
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
        page.addView(label(user.email, 16f, BochkinoColors.muted))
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
        installScreen(page)
    }

    override fun onDestroy() {
        authExecutor.shutdown()
        super.onDestroy()
    }
}
