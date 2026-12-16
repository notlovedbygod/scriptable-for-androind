package com.notlovedbygod.scriptable.runtime

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class TableRow(val title: String, val subtitle: String)

/** Запрос от скрипта к интерфейсу. Ответ приходит через [reply]. */
sealed class UiRequest {
    class Alert(
        val title: String,
        val message: String,
        val buttons: List<String>,
        val reply: CompletableDeferred<Int>,
    ) : UiRequest()

    class Prompt(
        val title: String,
        val hint: String,
        val defaultValue: String,
        val reply: CompletableDeferred<String?>,
    ) : UiRequest()

    class Table(
        val title: String,
        val rows: List<TableRow>,
        val reply: CompletableDeferred<Int?>,
    ) : UiRequest()

    class NotificationPermission(val reply: CompletableDeferred<Boolean>) : UiRequest()
}

/**
 * Мост между скриптом (поток JS) и Compose: скрипт кладёт запрос в очередь и ждёт ответа,
 * экран запуска (UiRequestHost) показывает первый запрос и завершает его deferred.
 */
object UiBridge {
    private val _requests = MutableStateFlow<List<UiRequest>>(emptyList())
    val requests: StateFlow<List<UiRequest>> = _requests.asStateFlow()

    suspend fun <T> request(
        session: RunSession,
        build: (CompletableDeferred<T>) -> UiRequest,
    ): T {
        val reply = CompletableDeferred<T>()
        val request = build(reply)
        _requests.update { it + request }
        session.beginUiWait()
        try {
            return reply.await()
        } finally {
            session.endUiWait()
            _requests.update { list -> list.filterNot { it === request } }
        }
    }
}
