package com.notlovedbygod.scriptable

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.notlovedbygod.scriptable.ui.AppNavHost
import com.notlovedbygod.scriptable.ui.theme.ScriptableTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.BLACK),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.BLACK),
        )
        super.onCreate(savedInstanceState)
        val initialRoute = intent.getStringExtra(EXTRA_ROUTE)
        setContent {
            ScriptableTheme {
                AppNavHost(initialRoute = initialRoute)
            }
        }
    }

    companion object {
        /** Экран, который нужно открыть сразу (например, "settings" из плитки). */
        const val EXTRA_ROUTE = "route"
    }
}
