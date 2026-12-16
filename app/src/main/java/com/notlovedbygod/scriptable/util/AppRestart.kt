package com.notlovedbygod.scriptable.util

import android.content.Context
import android.content.Intent
import android.os.Process
import com.notlovedbygod.scriptable.MainActivity

/**
 * Перезапускает процесс приложения. Это единственный способ остановить скрипт,
 * зависший в бесконечном цикле без вызовов API: нативный поток QuickJS нельзя
 * прервать извне, а закрывать рантайм во время выполнения небезопасно.
 */
fun restartApp(context: Context) {
    val intent = Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    context.startActivity(intent)
    Process.killProcess(Process.myPid())
}
