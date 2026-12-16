package com.notlovedbygod.scriptable.launch

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.notlovedbygod.scriptable.MainActivity
import com.notlovedbygod.scriptable.container
import com.notlovedbygod.scriptable.runtime.RunSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Плитка быстрых настроек: запускает скрипт, выбранный в настройках, в фоне. */
class ScriptTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        scope.launch { refreshTile() }
    }

    override fun onClick() {
        super.onClick()
        scope.launch {
            val meta = container.settings.tileScriptId.first()?.let { container.scripts.get(it) }
            if (meta == null) {
                openSettings()
            } else {
                ScriptWorker.enqueue(this@ScriptTileService, meta.id, RunSource.TILE)
                Toast.makeText(this@ScriptTileService, "Запуск «${meta.name}»…", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun refreshTile() {
        val tile = qsTile ?: return
        val meta = container.settings.tileScriptId.first()?.let { container.scripts.get(it) }
        tile.label = meta?.name ?: "Scriptable"
        tile.state = if (meta == null) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (meta == null) "Выберите скрипт" else "Запустить"
        }
        tile.updateTile()
    }

    private fun openSettings() {
        val intent = Intent(this, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_ROUTE, "settings")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
