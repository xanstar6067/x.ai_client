package com.adam.xai_client.data.repository

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.room.withTransaction
import com.adam.xai_client.data.local.database.AppDatabase
import com.adam.xai_client.data.local.entity.CharacterCardEntity
import com.adam.xai_client.data.local.entity.ChatCharacterEntity
import com.adam.xai_client.domain.model.CharacterCard
import com.adam.xai_client.domain.model.MAX_CHARACTER_AVATAR_BYTES
import com.adam.xai_client.domain.model.MAX_CHARACTER_AVATAR_DIMENSION
import com.adam.xai_client.domain.usecase.UserFacingException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

class CharacterRepository(
    private val database: AppDatabase,
    private val chatRepository: ChatRepository,
    private val contentResolver: ContentResolver
) {
    private val dao = database.characterDao()

    val cards = dao.observeCards().map { cards ->
        cards.map { CharacterCard(it.id, it.name, it.description, it.avatar) }
    }

    fun observeSelections(chatId: Long) = dao.observeSelections(chatId).map { selections ->
        selections.associate { it.characterId to it.enabled }
    }

    suspend fun save(id: Long?, name: String, description: String, avatar: ByteArray?) {
        require(name.isNotBlank() && description.isNotBlank()) { "Введите имя и описание персонажа." }
        require(avatar == null || avatar.size <= MAX_CHARACTER_AVATAR_BYTES) { "Аватар слишком большой." }
        val card = CharacterCardEntity(id ?: 0, name.trim(), description.trim(), avatar)
        database.withTransaction {
            if (id == null) {
                dao.insertCard(card)
            } else {
                val old = dao.getCard(id) ?: throw UserFacingException("Карточка персонажа удалена.")
                dao.updateCard(card)
                if (old.name != card.name || old.description != card.description) {
                    dao.getEnabledChatIds(id).forEach { chatRepository.invalidateServerContext(it) }
                }
            }
        }
    }

    suspend fun delete(id: Long) = database.withTransaction {
        dao.getEnabledChatIds(id).forEach { chatRepository.invalidateServerContext(it) }
        dao.deleteCard(id)
    }

    suspend fun setSelection(chatId: Long, characterId: Long, enabled: Boolean?) = database.withTransaction {
        val previous = dao.getEnabled(chatId, characterId)
        if (previous == enabled) return@withTransaction
        if (enabled == null) {
            dao.removeSelection(chatId, characterId)
        } else {
            if (!dao.cardExists(characterId) || database.chatDao().getChat(chatId) == null) {
                throw UserFacingException("Чат или карточка персонажа удалены.")
            }
            dao.upsertSelection(ChatCharacterEntity(chatId, characterId, enabled))
        }
        if ((previous == true) != (enabled == true)) chatRepository.invalidateServerContext(chatId)
    }

    suspend fun loadAvatar(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        try {
            val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { decoder, info, _ ->
                val size = info.size
                val ratio = MAX_CHARACTER_AVATAR_DIMENSION.toFloat() / maxOf(size.width, size.height)
                if (ratio < 1f) {
                    decoder.setTargetSize(
                        (size.width * ratio).toInt().coerceAtLeast(1),
                        (size.height * ratio).toInt().coerceAtLeast(1)
                    )
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            try {
                val output = ByteArrayOutputStream()
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output)) {
                    throw IOException("Avatar encoding failed")
                }
                output.toByteArray()
            } finally {
                bitmap.recycle()
            }
        } catch (_: IOException) {
            throw UserFacingException("Не удалось открыть изображение для аватара.")
        } catch (_: SecurityException) {
            throw UserFacingException("Нет доступа к изображению для аватара.")
        }
    }
}
