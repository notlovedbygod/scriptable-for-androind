package com.notlovedbygod.scriptable.launch

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.notlovedbygod.scriptable.runtime.RunSource
import com.notlovedbygod.scriptable.ui.run.RunRoute
import com.notlovedbygod.scriptable.ui.theme.ScriptableTheme
import com.notlovedbygod.scriptable.util.parseJsonObjectOrEmpty
import kotlinx.serialization.json.JsonObject

/** Экран запуска скрипта из ярлыка или виджета. */
class RunActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.BLACK),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.BLACK),
        )
        super.onCreate(savedInstanceState)
        val scriptId = intent.getStringExtra(EXTRA_SCRIPT_ID)
        if (scriptId == null) {
            finish()
            return
        }
        val runSource = RunSource.fromId(intent.getStringExtra(EXTRA_RUN_SOURCE)) ?: RunSource.SHORTCUT
        val args = parseJsonObjectOrEmpty(intent.getStringExtra(EXTRA_ARGS))
        setContent {
            ScriptableTheme {
                RunRoute(scriptId = scriptId, runSource = runSource, args = args, onClose = ::finish)
            }
        }
    }

    companion object {
        private const val EXTRA_SCRIPT_ID = "script_id"
        private const val EXTRA_RUN_SOURCE = "run_source"
        private const val EXTRA_ARGS = "args"

        fun intent(
            context: Context,
            scriptId: String,
            runSource: RunSource = RunSource.APP,
            args: JsonObject? = null,
        ): Intent = Intent(context, RunActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            // Уникальный data делает PendingIntent разных скриптов различимыми.
            .setData(Uri.parse("scriptable://run/$scriptId"))
            .putExtra(EXTRA_SCRIPT_ID, scriptId)
            .putExtra(EXTRA_RUN_SOURCE, runSource.id)
            .putExtra(EXTRA_ARGS, args?.toString())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
