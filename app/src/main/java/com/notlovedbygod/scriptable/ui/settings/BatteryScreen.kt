package com.notlovedbygod.scriptable.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.notlovedbygod.scriptable.ui.theme.blackTopBarColors

private data class VendorTips(val brands: Set<String>, val title: String, val steps: String)

private val VENDOR_TIPS = listOf(
    VendorTips(
        setOf("tecno", "infinix", "itel"),
        "Tecno / Infinix / itel (HiOS, XOS)",
        "• Phone Master (Телефон-мастер) → Управление автозапуском → включите Scriptable.\n" +
            "• Настройки → Батарея → Управление приложениями / «Оптимизация запуска» → Scriptable → «Вручную», " +
            "разрешите автозапуск, вторичный запуск и работу в фоне.\n" +
            "• В списке недавних приложений потяните карточку Scriptable вниз, чтобы закрепить её (замок).\n" +
            "• Отключите «Ультра-энергосбережение» и «Умную очистку памяти» для Scriptable.",
    ),
    VendorTips(
        setOf("xiaomi", "redmi", "poco"),
        "Xiaomi / Redmi / POCO (MIUI, HyperOS)",
        "• Настройки → Приложения → Scriptable → Автозапуск — включить.\n" +
            "• Там же → Контроль активности (Экономия энергии) → «Нет ограничений».\n" +
            "• Закрепите приложение в недавних (замок на карточке).",
    ),
    VendorTips(
        setOf("samsung"),
        "Samsung (One UI)",
        "• Настройки → Приложения → Scriptable → Батарея → «Без ограничений».\n" +
            "• Обслуживание устройства → Батарея → Ограничения фоновой работы — уберите Scriptable " +
            "из «спящих» и «глубоко спящих» приложений.",
    ),
    VendorTips(
        setOf("huawei", "honor"),
        "Huawei / Honor (EMUI, MagicOS)",
        "• Настройки → Батарея → Запуск приложений → Scriptable → «Управлять вручную», включите все три переключателя.",
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatteryScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var ignoring by remember { mutableStateOf(isIgnoringOptimizations(context)) }
    // Статус перечитывается при возврате из системных настроек.
    LifecycleResumeEffect(Unit) {
        ignoring = isIgnoringOptimizations(context)
        onPauseOrDispose { }
    }
    val manufacturer = Build.MANUFACTURER.lowercase()
    val tips = VENDOR_TIPS.sortedByDescending { tip -> tip.brands.any { manufacturer.contains(it) } }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = blackTopBarColors(),
                title = { Text("Батарея и фон") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Виджеты, плитка и скрипты по расписанию работают через WorkManager. Многие оболочки " +
                    "(особенно HiOS на Tecno, MIUI/HyperOS на Xiaomi) агрессивно «убивают» приложения в фоне, " +
                    "из-за чего виджеты перестают обновляться, а запуски по расписанию теряются.",
            )
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (ignoring) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    if (ignoring) {
                        "✓ Оптимизация батареи для Scriptable отключена"
                    } else {
                        "✗ Система ограничивает Scriptable в фоне (оптимизация батареи включена)"
                    },
                    modifier = Modifier.padding(12.dp),
                )
            }
            Button(onClick = { requestIgnoreOptimizations(context) }, modifier = Modifier.fillMaxWidth()) {
                Text("Отключить оптимизацию батареи")
            }
            OutlinedButton(onClick = { openAppDetails(context) }, modifier = Modifier.fillMaxWidth()) {
                Text("Открыть настройки приложения")
            }
            Text("Ваше устройство: ${Build.MANUFACTURER} ${Build.MODEL}", style = MaterialTheme.typography.labelLarge)
            tips.forEach { tip ->
                val current = tip.brands.any { manufacturer.contains(it) }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            if (current) "${tip.title} — ваше устройство" else tip.title,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(tip.steps, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Text(
                "Даже без ограничений Android не обновляет виджеты чаще раза в 15 минут, а в режиме " +
                    "Doze запуски откладываются до «окна обслуживания». Подробные инструкции для разных " +
                    "производителей: dontkillmyapp.com",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = { openUrl(context, "https://dontkillmyapp.com") }, modifier = Modifier.fillMaxWidth()) {
                Text("Открыть dontkillmyapp.com")
            }
        }
    }
}

private fun isIgnoringOptimizations(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

private fun requestIgnoreOptimizations(context: Context) {
    val request = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
    try {
        context.startActivity(request)
    } catch (e: ActivityNotFoundException) {
        // Некоторые прошивки убирают этот диалог — открываем общий список.
        startSafely(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
}

private fun openAppDetails(context: Context) {
    startSafely(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
}

private fun openUrl(context: Context, url: String) {
    startSafely(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
}

private fun startSafely(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        // Нечего открыть — тихо игнорируем.
    }
}
