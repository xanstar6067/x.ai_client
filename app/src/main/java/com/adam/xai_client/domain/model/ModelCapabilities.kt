package com.adam.xai_client.domain.model

private const val IMAGE_2_MODEL = "grok-imagine-image-2.0"
private const val VIDEO_15_MODEL = "grok-imagine-video-1.5"
const val GROK_43_MODEL_ID = "grok-4.3"
const val GROK_43_MODEL_NAME = "Grok 4.3"

// Retired IDs and their documented aliases in the xAI Management API model list.
// https://docs.grok.com/developers/migration/may-15-retirement
private val grok43Redirects = setOf(
    "grok-3",
    "grok-3-latest",
    "grok-3-beta",
    "grok-3-fast",
    "grok-3-fast-latest",
    "grok-3-fast-beta",
    "grok-4-0709",
    "grok-4",
    "grok-4-latest",
    "grok-4-fast-reasoning",
    "grok-4-fast-non-reasoning",
    "grok-4-1-fast-reasoning",
    "grok-4-1-fast-non-reasoning"
)

fun String?.redirectsToGrok43(): Boolean = this?.lowercase() in grok43Redirects

fun String?.isGrok43Model(): Boolean =
    equals(GROK_43_MODEL_ID, ignoreCase = true) || equals("$GROK_43_MODEL_ID-latest", ignoreCase = true)

fun String?.isGrok47Model(): Boolean = isModelFamily("grok-4.7")

fun String?.reasoningEffortOptions(): List<ReasoningEffort> = when {
    isGrok47Model() -> ReasoningEffort.entries
    isModelFamily("grok-3-mini") || isModelFamily("grok-4.20-multi-agent") ->
        listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH)
    else -> emptyList()
}

fun String?.supportsImageQuality(): Boolean = equals(IMAGE_2_MODEL, ignoreCase = true)

fun String?.imageEditSourceLimit(): Int = if (equals(IMAGE_2_MODEL, ignoreCase = true)) 5 else 1

fun String?.isVideo15Model(): Boolean = isModelFamily(VIDEO_15_MODEL)

fun String?.isVideo15LiteModel(): Boolean = isModelFamily("$VIDEO_15_MODEL-lite")

fun String?.videoResolutionOptions(): List<String> =
    if (isVideo15Model()) listOf("480p", "720p", "1080p") else listOf("480p", "720p")

private fun String?.isModelFamily(modelId: String): Boolean =
    equals(modelId, ignoreCase = true) || orEmpty().startsWith("$modelId-", ignoreCase = true)

fun AiModel.isImageGenerationModel(): Boolean {
    val normalizedId = id.lowercase()
    val normalizedName = name.lowercase()
    return normalizedId.startsWith("grok-imagine-image") ||
        normalizedName.startsWith("grok-imagine-image") ||
        normalizedId.startsWith("grok-2-image") ||
        normalizedName.startsWith("grok-2-image")
}

fun AiModel.isVideoGenerationModel(): Boolean {
    val normalizedId = id.lowercase()
    val normalizedName = name.lowercase()
    return normalizedId.startsWith("grok-imagine-video") ||
        normalizedName.startsWith("grok-imagine-video") ||
        outputModalities.any { it.equals("video", ignoreCase = true) }
}

fun AiModel.isTextChatModel(): Boolean {
    return !isImageGenerationModel() && !isVideoGenerationModel()
}

fun AiModel.supportsImageInput(): Boolean {
    return inputModalities.any { it.equals("image", ignoreCase = true) }
}

fun AiModel.supportsFileAttachments(): Boolean {
    val normalizedId = id.lowercase()
    val normalizedName = name.lowercase()
    return isTextChatModel() &&
        (
            normalizedId.startsWith("grok-4") ||
                normalizedName.startsWith("grok-4") ||
                aliases.any { it.lowercase().startsWith("grok-4") }
            )
}
