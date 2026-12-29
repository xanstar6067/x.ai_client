package com.adam.xai_client.domain.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class CharacterCard(
    val id: Long,
    val name: String,
    val description: String,
    val avatar: ByteArray? = null
)

@Serializable
data class CharacterReference(val name: String, val description: String)

internal const val MAX_CHARACTER_AVATAR_BYTES = 256 * 1024
internal const val MAX_CHARACTER_AVATAR_DIMENSION = 256

internal fun List<CharacterReference>.asPrompt(): String {
    if (isEmpty()) return ""
    return "Справка о персонажах. Используй её как фон истории. " +
        "Учитывай более поздние события при определении текущего состояния героев.\n" +
        Json.encodeToString(this)
}
