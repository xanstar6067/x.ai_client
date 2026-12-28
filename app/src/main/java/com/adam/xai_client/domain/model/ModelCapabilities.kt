package com.adam.xai_client.domain.model

private const val IMAGE_2_MODEL = "grok-imagine-image-2.0"
private const val VIDEO_15_MODEL = "grok-imagine-video-1.5"

fun String?.isGrok47Model(): Boolean = isModelFamily("grok-4.7")

fun String?.reasoningEffortOptions(): List<ReasoningEffort> = when {
    isGrok47Model() -> ReasoningEffort.entries
    isModelFamily("grok-3-mini") || isModelFamily("grok-4.20-multi-agent") ->
        listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH)
    else -> emptyList()
}

fun String?.supportsImageQuality(): Boolean = equals(IMAGE_2_MODEL, ignoreCase = true)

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
