package com.adam.xai_client.domain.model

data class GeneratedImage(
    val bytes: ByteArray? = null,
    val mimeType: String = "image/jpeg",
    val filePath: String? = null,
    val costInUsdTicks: Long? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GeneratedImage) return false
        return bytes.contentEquals(other.bytes) &&
            mimeType == other.mimeType &&
            filePath == other.filePath &&
            costInUsdTicks == other.costInUsdTicks
    }

    override fun hashCode(): Int {
        var result = bytes?.contentHashCode() ?: 0
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + (filePath?.hashCode() ?: 0)
        result = 31 * result + (costInUsdTicks?.hashCode() ?: 0)
        return result
    }
}

data class ImageGenerationOptions(
    val modelId: String,
    val prompt: String,
    val aspectRatio: String? = null,
    val resolution: String? = null,
    val sourceImageUrls: List<String> = emptyList(),
    val quality: ImageQuality = ImageQuality.AUTO
)

enum class ImageQuality(val apiValue: String, val label: String) {
    AUTO("auto", "Авто"),
    LOW("low", "Низкое"),
    MEDIUM("medium", "Среднее")
}
