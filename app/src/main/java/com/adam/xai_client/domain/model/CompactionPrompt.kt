package com.adam.xai_client.domain.model

data class CompactionPrompt(
    val id: Long,
    val name: String,
    val text: String
) {
    val isBuiltIn: Boolean get() = id == BUILT_IN.id

    companion object {
        val BUILT_IN = CompactionPrompt(
            id = 0,
            name = "Сохранить контекст",
            text = """
                Составь сводку, по которой можно продолжить разговор без исходной переписки. Пиши на языке разговора.
                Сохрани цель, конкретные факты, принятые решения, договорённости, ограничения и открытые вопросы.
                Укажи важные имена, числа, даты, последовательность событий и сведения из вложений, если они существенны.
                Отдели подтверждённое от предположений. В истории сохрани действия, отношения и текущее состояние героев.
                Если есть предыдущая сводка, объедини её актуальные сведения с последующими событиями.
                Не придумывай факты и не продолжай разговор. Верни только текст сводки.
            """.trimIndent()
        )
    }
}

data class CompactionPrompts(
    val custom: List<CompactionPrompt> = emptyList(),
    val activeId: Long = CompactionPrompt.BUILT_IN.id
) {
    val all: List<CompactionPrompt> get() = listOf(CompactionPrompt.BUILT_IN) + custom
    val active: CompactionPrompt get() = custom.firstOrNull { it.id == activeId } ?: CompactionPrompt.BUILT_IN
}
