package com.notlovedbygod.scriptable

import android.app.Application
import android.content.Context
import com.notlovedbygod.scriptable.data.ExampleScripts
import com.notlovedbygod.scriptable.data.KeychainStore
import com.notlovedbygod.scriptable.data.ScriptRepository
import com.notlovedbygod.scriptable.data.SettingsStore
import com.notlovedbygod.scriptable.runtime.InteractiveRuns
import com.notlovedbygod.scriptable.runtime.ScriptRunner
import com.notlovedbygod.scriptable.util.Notifications
import com.notlovedbygod.scriptable.widget.WidgetStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class ScriptableApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifications.createChannels(this)
        container.appScope.launch {
            ExampleScripts.seedIfNeeded(this@ScriptableApp, container.scripts, container.settings)
        }
    }
}

/** Простейший DI: все долгоживущие объекты приложения. */
class AppContainer(val context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    val scripts = ScriptRepository(context)
    val settings = SettingsStore(context)
    val keychain = KeychainStore(context)
    val widgets = WidgetStore(context)
    val runner = ScriptRunner(this)
    val interactive = InteractiveRuns(this)
}

val Context.container: AppContainer get() = (applicationContext as ScriptableApp).container
