package com.example.basketshot

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController

class MainActivity : Activity() {

    private lateinit var profile: Profile
    private var duel: DuelView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("basket", MODE_PRIVATE)
        val store = object : Store {
            override fun getInt(key: String, default: Int) = prefs.getInt(key, default)
            override fun putInt(key: String, value: Int) = prefs.edit().putInt(key, value).apply()
            override fun getString(key: String, default: String) = prefs.getString(key, default) ?: default
            override fun putString(key: String, value: String) = prefs.edit().putString(key, value).apply()
        }
        profile = Profile(store)
        showGame()
    }

    /** Il gioco normale, in verticale. */
    private fun showGame() {
        duel = null
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        setContentView(GameView(this, profile) { showDuel() })
        hideSystemBars()
    }

    /** Il 1 contro 1: schermo in orizzontale. */
    private fun showDuel() {
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val v = DuelView(this, profile) { showGame() }
        duel = v
        setContentView(v)
        hideSystemBars()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val d = duel
        if (d != null) d.onBack() else @Suppress("DEPRECATION") super.onBackPressed()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }
    }
}
