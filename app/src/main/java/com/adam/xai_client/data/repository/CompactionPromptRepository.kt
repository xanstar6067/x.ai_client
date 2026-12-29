package com.adam.xai_client.data.repository

import com.adam.xai_client.data.local.dao.CompactionPromptDao
import com.adam.xai_client.data.local.entity.CompactionPromptEntity
import com.adam.xai_client.domain.model.CompactionPrompt
import com.adam.xai_client.domain.model.CompactionPrompts
import com.adam.xai_client.domain.usecase.UserFacingException
import kotlinx.coroutines.flow.map

class CompactionPromptRepository(private val dao: CompactionPromptDao) {
    val prompts = dao.observePrompts().map { prompts ->
        CompactionPrompts(
            custom = prompts.map { it.asDomain() },
            activeId = prompts.firstOrNull { it.active }?.id ?: CompactionPrompt.BUILT_IN.id
        )
    }

    suspend fun activePrompt(): CompactionPrompt = dao.getActive()?.asDomain() ?: CompactionPrompt.BUILT_IN

    suspend fun setActive(id: Long) = dao.setActive(id)

    suspend fun save(id: Long?, name: String, text: String) {
        require(name.isNotBlank() && text.isNotBlank()) { "Введите название и текст промпта." }
        if (id == null) {
            dao.insert(CompactionPromptEntity(name = name.trim(), text = text.trim(), active = false))
        } else if (dao.update(id, name.trim(), text.trim()) == 0) {
            throw UserFacingException("Промпт удалён.")
        }
    }

    suspend fun delete(id: Long) = dao.delete(id)
}
