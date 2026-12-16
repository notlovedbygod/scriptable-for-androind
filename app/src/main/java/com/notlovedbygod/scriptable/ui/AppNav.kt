package com.notlovedbygod.scriptable.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.notlovedbygod.scriptable.runtime.RunSource
import com.notlovedbygod.scriptable.ui.docs.DocsScreen
import com.notlovedbygod.scriptable.ui.editor.EditorScreen
import com.notlovedbygod.scriptable.ui.list.ScriptListScreen
import com.notlovedbygod.scriptable.ui.run.RunRoute
import com.notlovedbygod.scriptable.ui.settings.BatteryScreen
import com.notlovedbygod.scriptable.ui.settings.SettingsScreen
import com.notlovedbygod.scriptable.util.EmptyJsonObject

private object Routes {
    const val LIST = "list"
    const val EDITOR = "editor/{id}"
    const val RUN = "run/{id}"
    const val SETTINGS = "settings"
    const val BATTERY = "battery"
    const val DOCS = "docs"

    fun editor(id: String) = "editor/$id"
    fun run(id: String) = "run/$id"
}

@Composable
fun AppNavHost(initialRoute: String? = null) {
    val nav = rememberNavController()
    var initialHandled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(initialRoute) {
        if (!initialHandled && initialRoute == Routes.SETTINGS) nav.navigate(Routes.SETTINGS)
        initialHandled = true
    }

    NavHost(navController = nav, startDestination = Routes.LIST) {
        composable(Routes.LIST) {
            ScriptListScreen(
                onOpen = { nav.navigate(Routes.editor(it)) },
                onRun = { nav.navigate(Routes.run(it)) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
                onDocs = { nav.navigate(Routes.DOCS) },
            )
        }
        composable(Routes.EDITOR) { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            EditorScreen(
                scriptId = id,
                onBack = { nav.popBackStack() },
                onRun = { nav.navigate(Routes.run(id)) },
                onDocs = { nav.navigate(Routes.DOCS) },
            )
        }
        composable(Routes.RUN) { entry ->
            RunRoute(
                scriptId = entry.arguments?.getString("id").orEmpty(),
                runSource = RunSource.APP,
                args = EmptyJsonObject,
                onClose = { nav.popBackStack() },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { nav.popBackStack() },
                onBattery = { nav.navigate(Routes.BATTERY) },
                onDocs = { nav.navigate(Routes.DOCS) },
            )
        }
        composable(Routes.BATTERY) { BatteryScreen(onBack = { nav.popBackStack() }) }
        composable(Routes.DOCS) { DocsScreen(onBack = { nav.popBackStack() }) }
    }
}
