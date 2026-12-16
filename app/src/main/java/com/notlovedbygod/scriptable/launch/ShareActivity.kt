package com.notlovedbygod.scriptable.launch

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import com.notlovedbygod.scriptable.runtime.RunSource
import com.notlovedbygod.scriptable.ui.components.ScriptPickerScreen
import com.notlovedbygod.scriptable.ui.run.RunRoute
import com.notlovedbygod.scriptable.ui.theme.ScriptableTheme
import com.notlovedbygod.scriptable.util.readBytesLimited
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Цель «Поделиться»: пользователь выбирает скрипт, текст передаётся в app.args.text. */
class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.BLACK),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.BLACK),
        )
        super.onCreate(savedInstanceState)
        val sharedIntent = intent
        setContent {
            ScriptableTheme {
                ShareFlow(sharedIntent, onClose = ::finish)
            }
        }
    }

    @Composable
    private fun ShareFlow(sharedIntent: Intent, onClose: () -> Unit) {
        var text by remember { mutableStateOf<String?>(null) }
        var pickedId by rememberSaveable { mutableStateOf<String?>(null) }
        LaunchedEffect(sharedIntent) { text = readSharedText(sharedIntent) }

        val currentText = text
        val picked = pickedId
        if (picked == null || currentText == null) {
            ScriptPickerScreen(
                title = "Запустить скрипт",
                subtitle = currentText?.let { "Текст: ${it.take(120)}" } ?: "Чтение данных…",
                onPick = { if (currentText != null) pickedId = it },
                onClose = onClose,
            )
        } else {
            val args = remember(currentText) {
                buildJsonObject {
                    put("text", currentText)
                    put("subject", sharedIntent.getStringExtra(Intent.EXTRA_SUBJECT))
                }
            }
            RunRoute(scriptId = picked, runSource = RunSource.SHARE, args = args, onClose = onClose)
        }
    }

    private suspend fun readSharedText(source: Intent): String {
        source.getCharSequenceExtra(Intent.EXTRA_TEXT)?.let { return it.toString() }
        val uri = IntentCompat.getParcelableExtra(source, Intent.EXTRA_STREAM, Uri::class.java) ?: return ""
        return withContext(Dispatchers.IO) {
            runCatching {
                contentResolver.openInputStream(uri)?.use { String(it.readBytesLimited(MAX_SHARED_BYTES), Charsets.UTF_8) }
            }.getOrNull().orEmpty()
        }
    }

    private companion object {
        const val MAX_SHARED_BYTES = 1024L * 1024
    }
}
