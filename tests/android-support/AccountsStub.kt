package com.example.courseproject

import android.content.Context

// Used only for JVM compilation of Film.kt; these tests do not exercise networking.
internal class Accounts {
    val catalogueApi: BochkinoApi? = null
    companion object {
        fun get(context: Context): Accounts = error("Network access is not part of this test")
    }
}
