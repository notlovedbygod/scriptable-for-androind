package com.notlovedbygod.scriptable.data

import kotlinx.serialization.Serializable

/** Метаданные скрипта. Сам код хранится в отдельном файле scripts/<id>.js. */
@Serializable
data class ScriptMeta(
    val id: String,
    val name: String,
    val emoji: String = DEFAULT_EMOJI,
    val color: Long = DEFAULT_COLOR,
    val createdAt: Long = 0L,
    val lastRunAt: Long? = null,
    /** Интервал фонового запуска по расписанию в минутах; 0 — расписание выключено. */
    val scheduleMinutes: Int = 0,
) {
    val colorInt: Int get() = color.toInt()

    companion object {
        const val DEFAULT_EMOJI = "📜"
        const val DEFAULT_COLOR = 0xFF5C6BC0L

        val PALETTE: List<Long> = listOf(
            0xFF5C6BC0L, 0xFF42A5F5L, 0xFF26A69AL, 0xFF66BB6AL,
            0xFFFFCA28L, 0xFFFF7043L, 0xFFEC407AL, 0xFF8D6E63L,
            0xFF78909CL, 0xFF212121L,
        )
    }
}

@Serializable
internal data class ScriptIndex(val scripts: List<ScriptMeta> = emptyList())
