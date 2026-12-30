package com.adam.xai_client.data.remote.client

import com.adam.xai_client.data.remote.api.XaiApiClient
import com.adam.xai_client.data.remote.api.ChatStreamDelta
import com.adam.xai_client.data.remote.api.DownloadedVideo
import com.adam.xai_client.data.remote.api.ModelCatalog
import com.adam.xai_client.data.remote.api.RemoteGeneratedVideo
import com.adam.xai_client.data.remote.api.TokenUsage
import com.adam.xai_client.data.remote.api.UploadedFile
import com.adam.xai_client.data.remote.dto.ApiChatMessage
import com.adam.xai_client.data.remote.dto.ApiMessageAttachmentKind
import com.adam.xai_client.data.remote.dto.ChatCompletionResponseDto
import com.adam.xai_client.data.remote.dto.ImageEditRequestDto
import com.adam.xai_client.data.remote.dto.ImageGenerationModelsResponseDto
import com.adam.xai_client.data.remote.dto.ImageGenerationRequestDto
import com.adam.xai_client.data.remote.dto.ImageReferenceDto
import com.adam.xai_client.data.remote.dto.ImageResponseDto
import com.adam.xai_client.data.remote.dto.LanguageModelsResponseDto
import com.adam.xai_client.data.remote.dto.ModelsResponseDto
import com.adam.xai_client.data.remote.dto.ResponsesResponseDto
import com.adam.xai_client.data.remote.dto.ResponsesRequestDto
import com.adam.xai_client.data.remote.dto.ResponsesStreamEventDto
import com.adam.xai_client.data.remote.dto.UploadedFileDto
import com.adam.xai_client.data.remote.dto.VideoGenerationRequestDto
import com.adam.xai_client.data.remote.dto.VideoGenerationStartResponseDto
import com.adam.xai_client.data.remote.dto.VideoGenerationStatusResponseDto
import com.adam.xai_client.data.remote.dto.VideoGenerationModelsResponseDto
import com.adam.xai_client.data.remote.dto.VideoEditRequestDto
import com.adam.xai_client.data.remote.dto.VideoReferenceDto
import com.adam.xai_client.data.remote.dto.asDomain
import com.adam.xai_client.data.remote.dto.chatCompletionRequestDto
import com.adam.xai_client.data.remote.dto.outputTextContent
import com.adam.xai_client.data.remote.dto.responsesRequestDto
import com.adam.xai_client.domain.model.AiModel
import com.adam.xai_client.domain.model.ChatModelSettings
import com.adam.xai_client.domain.model.GeneratedImage
import com.adam.xai_client.domain.model.ImageGenerationOptions
import com.adam.xai_client.domain.model.supportsImageQuality
import com.adam.xai_client.domain.model.imageEditSourceLimit
import com.adam.xai_client.domain.model.VideoGenerationOptions
import com.adam.xai_client.domain.model.VideoGenerationProgress
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.accept
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.Headers
import io.ktor.http.headers
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Base64
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.minutes

class KtorXaiApiClient(
    private val httpClient: HttpClient = HttpClient(OkHttp) {
        install(ContentNegotiation) {
            json(
                Json {
                    ignoreUnknownKeys = true
                    explicitNulls = false
                }
            )
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 360_000
            connectTimeoutMillis = 30_000
            socketTimeoutMillis = 360_000
        }
    },
    private val onUsage: suspend (modelId: String, usage: TokenUsage?, costInUsdTicks: Long?) -> Unit =
        { _, _, _ -> }
) : XaiApiClient {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    override suspend fun getModels(apiKey: String, baseUrl: String): ModelCatalog {
        val languageModels = try {
            val response = httpClient.get(endpoint(baseUrl, "/language-models")) {
                bearerAuth(apiKey)
            }
            response.ensureSuccess()
            response.body<LanguageModelsResponseDto>().models.map { it.asDomain() }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            null
        }
        val textModels = languageModels ?: run {
            // Fall back to the legacy minimal endpoint for custom/older xAI-compatible gateways.
            val response = httpClient.get(endpoint(baseUrl, "/models")) {
                bearerAuth(apiKey)
            }
            response.ensureSuccess()
            response.body<ModelsResponseDto>().data.map { it.asDomain() }
        }

        val imageModels = try {
            val response = httpClient.get(endpoint(baseUrl, "/image-generation-models")) {
                bearerAuth(apiKey)
            }
            response.ensureSuccess()
            response.body<ImageGenerationModelsResponseDto>().models.map { it.asDomain() }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            null
        }

        val videoModels = try {
            val response = httpClient.get(endpoint(baseUrl, "/video-generation-models")) {
                bearerAuth(apiKey)
            }
            response.ensureSuccess()
            response.body<VideoGenerationModelsResponseDto>().models.map { it.asDomain() }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            null
        }

        return ModelCatalog(
            models = (textModels + imageModels.orEmpty() + videoModels.orEmpty()).mergeModelsById(),
            isComplete = languageModels != null && imageModels != null && videoModels != null
        )
    }

    override suspend fun sendChatRequest(
        apiKey: String,
        baseUrl: String,
        modelId: String,
        messages: List<ApiChatMessage>,
        modelSettings: ChatModelSettings,
        promptCacheKey: String?,
        previousResponseId: String?
    ): String {
        if (modelId.usesResponsesApi() || modelSettings.webSearchEnabled || messages.requiresResponsesApi()) {
            return sendResponsesRequest(
                apiKey = apiKey,
                baseUrl = baseUrl,
                modelId = modelId,
                messages = messages,
                modelSettings = modelSettings,
                promptCacheKey = promptCacheKey,
                previousResponseId = previousResponseId
            )
        }

        val response = httpClient.post(endpoint(baseUrl, "/chat/completions")) {
            bearerAuth(apiKey)
            accept(ContentType.Text.EventStream)
            headers {
                append(HttpHeaders.CacheControl, "no-cache")
                promptCacheKey?.let { append(X_GROK_CONV_ID_HEADER, it) }
            }
            contentType(ContentType.Application.Json)
            setBody(
                chatCompletionRequestDto(
                    model = modelId,
                    messages = messages,
                    stream = false,
                    settings = modelSettings
                )
            )
        }
        response.ensureSuccess()
        val completion = response.body<ChatCompletionResponseDto>()
        onUsage(modelId, completion.usage?.asDomain(), completion.usage?.costInUsdTicks)
        return completion.choices.firstOrNull()?.message?.content.orEmpty()
    }

    override fun streamChatRequest(
        apiKey: String,
        baseUrl: String,
        modelId: String,
        messages: List<ApiChatMessage>,
        modelSettings: ChatModelSettings,
        promptCacheKey: String?,
        previousResponseId: String?
    ): Flow<ChatStreamDelta> = flow {
        val response = if (previousResponseId != null || modelId.usesResponsesApi() ||
            modelSettings.webSearchEnabled || messages.requiresResponsesApi()
        ) {
            streamResponsesRequest(
                apiKey = apiKey,
                baseUrl = baseUrl,
                modelId = modelId,
                messages = messages,
                modelSettings = modelSettings,
                promptCacheKey = promptCacheKey,
                previousResponseId = previousResponseId
            )
        } else {
            streamChatCompletionsRequest(
                apiKey = apiKey,
                baseUrl = baseUrl,
                modelId = modelId,
                messages = messages,
                modelSettings = modelSettings,
                promptCacheKey = promptCacheKey
            )
        }
        var usage: TokenUsage? = null
        var costInUsdTicks: Long? = null
        response.collect { delta ->
            delta.tokenUsage?.let {
                usage = it
                it.costInUsdTicks?.let { cost -> costInUsdTicks = cost }
            }
            emit(delta)
        }
        onUsage(modelId, usage, costInUsdTicks)
    }

    override suspend fun uploadFile(
        apiKey: String,
        baseUrl: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): UploadedFile {
        val response = httpClient.submitFormWithBinaryData(
            url = endpoint(baseUrl, "/files"),
            formData = formData {
                append("purpose", "assistants")
                append(
                    key = "file",
                    value = bytes,
                    headers = Headers.build {
                        append(HttpHeaders.ContentType, mimeType)
                        append(HttpHeaders.ContentDisposition, "filename=\"${fileName.escapeMultipartFilename()}\"")
                    }
                )
            }
        ) {
            bearerAuth(apiKey)
        }
        response.ensureSuccess()
        val uploaded = response.body<UploadedFileDto>()
        return UploadedFile(
            id = uploaded.id,
            filename = uploaded.filename,
            bytes = uploaded.bytes
        )
    }

    override suspend fun generateImage(
        apiKey: String,
        baseUrl: String,
        options: ImageGenerationOptions
    ): GeneratedImage {
        val sourceImages = options.sourceImageUrls.map { ImageReferenceDto(url = it.trim()) }
        require(sourceImages.size <= options.modelId.imageEditSourceLimit()) {
            "Слишком много исходных изображений для выбранной модели."
        }
        require(sourceImages.none { it.url.isBlank() }) { "Укажите адрес исходного изображения." }
        val quality = options.quality.apiValue.takeIf { options.modelId.supportsImageQuality() }
        val path = if (sourceImages.isEmpty()) "/images/generations" else "/images/edits"
        val response = httpClient.post(endpoint(baseUrl, path)) {
            bearerAuth(apiKey)
            contentType(ContentType.Application.Json)
            if (sourceImages.isEmpty()) {
                setBody(
                    ImageGenerationRequestDto(
                        model = options.modelId,
                        prompt = options.prompt,
                        n = 1,
                        aspectRatio = options.aspectRatio,
                        resolution = options.resolution,
                        quality = quality
                    )
                )
            } else {
                setBody(
                    ImageEditRequestDto(
                        model = options.modelId,
                        prompt = options.prompt,
                        image = sourceImages.singleOrNull(),
                        images = sourceImages.takeIf { it.size > 1 },
                        aspectRatio = options.aspectRatio,
                        resolution = options.resolution,
                        quality = quality
                    )
                )
            }
        }
        response.ensureSuccess()
        val body = response.body<ImageResponseDto>()
        val imageData = body.data.firstOrNull()
            ?: throw XaiApiException(200, "Image API did not return image data.")
        if (imageData.b64Json != null || imageData.url != null) {
            onUsage(options.modelId, null, body.usage?.costInUsdTicks)
        }
        imageData.b64Json?.let { base64 ->
            return GeneratedImage(
                bytes = Base64.getDecoder().decode(base64),
                costInUsdTicks = body.usage?.costInUsdTicks
            )
        }
        val imageUrl = imageData.url
            ?: throw XaiApiException(200, "Image API did not return image data.")
        return downloadGeneratedImage(imageUrl).copy(costInUsdTicks = body.usage?.costInUsdTicks)
    }

    override suspend fun generateVideo(
        apiKey: String,
        baseUrl: String,
        options: VideoGenerationOptions,
        onProgress: (VideoGenerationProgress) -> Unit
    ): RemoteGeneratedVideo {
        val sourceImageUrl = options.sourceImageUrl?.trim().orEmpty()
        val sourceVideoPath = options.sourceVideoFilePath?.trim().orEmpty()
        val sourceVideoReference = if (sourceVideoPath.isNotBlank()) {
            val sourceVideo = File(sourceVideoPath)
            if (!sourceVideo.exists()) {
                throw XaiApiException(200, "Source video file was not found.")
            }
            val uploaded = uploadFile(
                apiKey = apiKey,
                baseUrl = baseUrl,
                fileName = options.sourceVideoFileName ?: sourceVideo.name,
                mimeType = options.sourceVideoMimeType ?: "video/mp4",
                bytes = sourceVideo.readBytes()
            )
            VideoReferenceDto(fileId = uploaded.id)
        } else {
            null
        }
        val path = if (sourceVideoReference != null) "/videos/edits" else "/videos/generations"
        val response = httpClient.post(endpoint(baseUrl, path)) {
            bearerAuth(apiKey)
            contentType(ContentType.Application.Json)
            if (sourceVideoReference != null) {
                setBody(
                    VideoEditRequestDto(
                        model = options.modelId,
                        prompt = options.prompt,
                        video = sourceVideoReference,
                        duration = options.durationSeconds.coerceIn(1, 15),
                        aspectRatio = options.aspectRatio,
                        resolution = options.resolution
                    )
                )
            } else {
                setBody(
                    VideoGenerationRequestDto(
                        model = options.modelId,
                        prompt = options.prompt,
                        image = sourceImageUrl.takeIf { it.isNotBlank() }?.let { VideoReferenceDto(url = it) },
                        duration = options.durationSeconds.coerceIn(1, 15),
                        aspectRatio = options.aspectRatio,
                        resolution = options.resolution
                    )
                )
            }
        }
        response.ensureSuccess()
        val requestId = response.body<VideoGenerationStartResponseDto>().requestId
        onProgress(VideoGenerationProgress(requestId = requestId, status = "pending", progress = 0))

        val startedAt = System.currentTimeMillis()
        while (true) {
            delay(VIDEO_POLL_INTERVAL_MS)
            val statusResponse = httpClient.get(endpoint(baseUrl, "/videos/$requestId")) {
                bearerAuth(apiKey)
            }
            statusResponse.ensureSuccess()
            val status = statusResponse.body<VideoGenerationStatusResponseDto>()
            onProgress(
                VideoGenerationProgress(
                    requestId = requestId,
                    status = status.status,
                    progress = status.progress
                )
            )
            when (status.status.lowercase()) {
                "done" -> {
                    val video = status.video
                    val url = video?.url
                        ?: throw XaiApiException(200, "Video API did not return a video URL.")
                    onUsage(options.modelId, null, status.usage?.costInUsdTicks)
                    return RemoteGeneratedVideo(
                        url = url,
                        durationSeconds = video.duration,
                        respectModeration = video.respectModeration,
                        requestId = requestId,
                        costInUsdTicks = status.usage?.costInUsdTicks
                    )
                }
                "failed" -> {
                    val message = status.error?.message
                        ?: status.error?.code
                        ?: "Video generation failed."
                    throw XaiApiException(200, message)
                }
                "expired" -> throw XaiApiException(200, "Video generation request expired.")
                else -> {
                    if (System.currentTimeMillis() - startedAt > VIDEO_POLL_TIMEOUT_MS) {
                        throw XaiApiException(200, "Video generation timed out. The request id is $requestId.")
                    }
                }
            }
        }
    }

    override suspend fun downloadGeneratedVideo(url: String): DownloadedVideo {
        val response = httpClient.get(url)
        response.ensureSuccess()
        val mimeType = response.headers[HttpHeaders.ContentType]
            ?.substringBefore(";")
            ?.ifBlank { null }
            ?: "video/mp4"
        return DownloadedVideo(
            bytes = response.body(),
            mimeType = mimeType
        )
    }

    private suspend fun downloadGeneratedImage(url: String): GeneratedImage {
        val response = httpClient.get(url)
        response.ensureSuccess()
        val mimeType = response.headers[HttpHeaders.ContentType]
            ?.substringBefore(";")
            ?.ifBlank { null }
            ?: "image/jpeg"
        return GeneratedImage(
            bytes = response.body(),
            mimeType = mimeType
        )
    }

    private suspend fun sendResponsesRequest(
        apiKey: String,
        baseUrl: String,
        modelId: String,
        messages: List<ApiChatMessage>,
        modelSettings: ChatModelSettings,
        promptCacheKey: String?,
        previousResponseId: String?
    ): String {
        val request = responsesRequestDto(
            model = modelId,
            messages = messages,
            stream = false,
            settings = modelSettings.forResponsesApi(modelId),
            promptCacheKey = promptCacheKey,
            previousResponseId = previousResponseId
        )
        val response = httpClient.post(endpoint(baseUrl, "/responses")) {
            bearerAuth(apiKey)
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        response.ensureSuccess(request.debugShape())
        val completion = response.body<ResponsesResponseDto>()
        onUsage(modelId, completion.usage?.asDomain(), completion.usage?.costInUsdTicks)
        return completion.outputTextContent()
    }

    private fun streamChatCompletionsRequest(
        apiKey: String,
        baseUrl: String,
        modelId: String,
        messages: List<ApiChatMessage>,
        modelSettings: ChatModelSettings,
        promptCacheKey: String?
    ): Flow<ChatStreamDelta> = flow {
        httpClient.preparePost(endpoint(baseUrl, "/chat/completions")) {
            bearerAuth(apiKey)
            headers {
                promptCacheKey?.let { append(X_GROK_CONV_ID_HEADER, it) }
            }
            contentType(ContentType.Application.Json)
            setBody(
                chatCompletionRequestDto(
                    model = modelId,
                    messages = messages,
                    stream = true,
                    settings = modelSettings
                )
            )
        }.execute { response ->
            response.ensureSuccess()
            response.readChatStream(onJson = { emitCompletion(it) }) { payload ->
                if (payload == "[DONE]") true else {
                    emitEvent(payload)
                    false
                }
            }
        }
    }

    private fun streamResponsesRequest(
        apiKey: String,
        baseUrl: String,
        modelId: String,
        messages: List<ApiChatMessage>,
        modelSettings: ChatModelSettings,
        promptCacheKey: String?,
        previousResponseId: String?
    ): Flow<ChatStreamDelta> = flow {
        val request = responsesRequestDto(
            model = modelId,
            messages = messages,
            stream = true,
            settings = modelSettings.forResponsesApi(modelId),
            promptCacheKey = promptCacheKey,
            previousResponseId = previousResponseId
        )
        httpClient.preparePost(endpoint(baseUrl, "/responses")) {
            bearerAuth(apiKey)
            contentType(ContentType.Application.Json)
            setBody(request)
        }.execute { response ->
            response.ensureSuccess(request.debugShape())
            response.readChatStream { emitResponsesEvent(it) }
        }
    }

    private suspend fun HttpResponse.readChatStream(
        onJson: (suspend (String) -> Unit)? = null,
        onEvent: suspend (String) -> Boolean
    ) {
        val channel = bodyAsChannel()
        val eventLines = mutableListOf<String>()
        var receivedData = false
        while (true) {
            val line = try {
                channel.readUTF8Line()
            } catch (exception: IOException) {
                throw XaiApiException(200, INCOMPLETE_STREAM_MESSAGE, exception)
            }
            if (line == null || line.isBlank()) {
                val payload = eventLines.joinToString("\n").trim()
                if (payload.isNotEmpty() && onEvent(payload)) return
                if (line == null) throw XaiApiException(200, INCOMPLETE_STREAM_MESSAGE)
                eventLines.clear()
            } else if (line.startsWith("data:")) {
                receivedData = true
                eventLines += line.removePrefix("data:").trimStart()
            } else if (!receivedData && onJson != null && line.startsWith("{")) {
                // Some compatible servers return a single JSON completion despite stream=true.
                onJson(line)
                return
            }
        }
    }

    private suspend fun kotlinx.coroutines.flow.FlowCollector<ChatStreamDelta>.emitCompletion(data: String) {
        throwIfApiError(data)
        val completion = json.decodeFromString<ChatCompletionResponseDto>(data)
        val message = completion.choices.firstOrNull()?.message
        val content = message?.content.orEmpty()
        val reasoningContent = message?.reasoning_content.orEmpty()
        val tokenUsage = completion.usage?.asDomain()
        if (content.isNotEmpty() || reasoningContent.isNotEmpty() || tokenUsage != null) {
            emit(
                ChatStreamDelta(
                    content = content,
                    reasoningContent = reasoningContent,
                    tokenUsage = tokenUsage
                )
            )
        }
    }

    private suspend fun kotlinx.coroutines.flow.FlowCollector<ChatStreamDelta>.emitEvent(payload: String) {
        throwIfApiError(payload)
        val chunk = json.decodeFromString<ChatCompletionResponseDto>(payload)
        val delta = chunk.choices.firstOrNull()?.delta
        val content = delta?.content.orEmpty()
        val reasoningContent = delta?.reasoning_content.orEmpty()
        val tokenUsage = chunk.usage?.asDomain()
        if (content.isNotEmpty() || reasoningContent.isNotEmpty() || tokenUsage != null) {
            emit(
                ChatStreamDelta(
                    content = content,
                    reasoningContent = reasoningContent,
                    tokenUsage = tokenUsage
                )
            )
        }
    }

    private suspend fun kotlinx.coroutines.flow.FlowCollector<ChatStreamDelta>.emitResponsesEvent(payload: String): Boolean {
        if (payload == "[DONE]") throw XaiApiException(200, INCOMPLETE_STREAM_MESSAGE)

        throwIfApiError(payload)
        val event = try {
            json.decodeFromString<ResponsesStreamEventDto>(payload)
        } catch (exception: SerializationException) {
            throw XaiApiException(200, INCOMPLETE_STREAM_MESSAGE, exception)
        }
        when (event.type) {
            "response.completed" -> {
                val completed = event.response ?: throw XaiApiException(200, INCOMPLETE_STREAM_MESSAGE)
                emit(
                    ChatStreamDelta(
                        tokenUsage = completed.usage?.asDomain(),
                        responseId = completed.id?.takeIf { it.isNotBlank() }
                    )
                )
                return true
            }
            "response.failed", "response.incomplete" -> throw XaiApiException(200, INCOMPLETE_STREAM_MESSAGE)
            "error" -> throw XaiApiException(200, payload.stringField("message") ?: INCOMPLETE_STREAM_MESSAGE)
        }
        val reasoningDelta = if (event.type?.contains("reasoning", ignoreCase = true) == true) {
            event.delta?.takeIf { it.isNotEmpty() }
                ?: event.text?.takeIf { it.isNotEmpty() }
                ?: payload.stringField("delta")
                ?: payload.stringField("text")
                ?: payload.stringField("summary")
        } else {
            null
        }
        when (event.type) {
            "response.output_text.delta" -> event.delta?.takeIf { it.isNotEmpty() }?.let {
                emit(ChatStreamDelta(content = it))
            }
        }
        reasoningDelta?.let {
            emit(ChatStreamDelta(reasoningContent = it))
        }
        return false
    }

    private fun throwIfApiError(payload: String) {
        val root = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return
        val error = root["error"]?.jsonObjectOrNull() ?: return
        val message = error["message"]?.jsonPrimitive?.content
            ?: error["code"]?.jsonPrimitive?.content
            ?: payload.take(500)
        throw XaiApiException(200, message)
    }

    private fun String.stringField(name: String): String? {
        val root = runCatching { json.parseToJsonElement(this).jsonObject }.getOrNull() ?: return null
        return (root[name] as? JsonPrimitive)
            ?.contentOrNull
            ?.takeIf { it.isNotEmpty() }
    }

    private fun JsonElement.jsonObjectOrNull(): JsonObject? = this as? JsonObject

    private fun endpoint(baseUrl: String, path: String): String {
        return baseUrl.trim().trimEnd('/') + path
    }

    private fun String.escapeMultipartFilename(): String {
        return replace("\\", "\\\\").replace("\"", "\\\"")
    }

    private fun String.usesResponsesApi(): Boolean {
        return lowercase().startsWith("grok-4")
    }

    private fun String.usesMultiAgentResponsesApi(): Boolean {
        return lowercase().startsWith("grok-4.20-multi-agent")
    }

    private fun List<ApiChatMessage>.requiresResponsesApi(): Boolean {
        return any { message ->
            message.attachments.any { it.kind == ApiMessageAttachmentKind.DOCUMENT }
        }
    }

    private fun ChatModelSettings.forResponsesApi(modelId: String): ChatModelSettings {
        return if (modelId.usesMultiAgentResponsesApi()) copy(maxTokens = null) else this
    }

    private fun List<AiModel>.mergeModelsById(): List<AiModel> {
        return groupBy { it.id }
            .values
            .map { models -> models.reduce { accumulated, next -> accumulated.mergeWith(next) } }
    }

    private fun AiModel.mergeWith(other: AiModel): AiModel {
        return copy(
            name = name.ifBlank { other.name.ifBlank { id } },
            aliases = (aliases + other.aliases).distinct(),
            fingerprint = fingerprint ?: other.fingerprint,
            version = version ?: other.version,
            inputModalities = (inputModalities + other.inputModalities).distinct(),
            outputModalities = (outputModalities + other.outputModalities).distinct(),
            maxPromptLength = maxPromptLength ?: other.maxPromptLength,
            promptTextTokenPrice = promptTextTokenPrice ?: other.promptTextTokenPrice,
            cachedPromptTextTokenPrice = cachedPromptTextTokenPrice ?: other.cachedPromptTextTokenPrice,
            completionTextTokenPrice = completionTextTokenPrice ?: other.completionTextTokenPrice,
            promptImageTokenPrice = promptImageTokenPrice ?: other.promptImageTokenPrice,
            searchPrice = searchPrice ?: other.searchPrice,
            imagePrice = imagePrice ?: other.imagePrice
        )
    }

    private fun ResponsesRequestDto.debugShape(): String {
        val inputs = when (val root = input) {
            is JsonPrimitive -> "string:${root.content.length}"
            is JsonArray -> root.joinToString(prefix = "[", postfix = "]") { element ->
                val message = element.jsonObject
                val role = message["role"]?.jsonPrimitive?.content.orEmpty()
                val contentShape = when (val content = message["content"]) {
                    is JsonPrimitive -> "string:${content.content.length}"
                    is JsonArray -> "array:${content.size}"
                    else -> content?.let { it::class.simpleName }.orEmpty()
                }
                "$role/$contentShape"
            }
            else -> root::class.simpleName.orEmpty()
        }
        return "model=$model previous=${previousResponseId != null} input=$inputs"
    }

    private suspend fun HttpResponse.ensureSuccess(requestDebugShape: String? = null) {
        if (status.isSuccess()) return

        val rawBody = bodyAsText().take(500)
        val readable = when (status.value) {
            401, 403 -> "Ошибка авторизации: проверьте API-ключ."
            in 500..599 -> "Ошибка сервера xAI (${status.value}). Попробуйте позже."
            else -> rawBody.ifBlank { "HTTP ${status.value}: ${status.description}" }
        }
        throw XaiApiException(
            statusCode = status.value,
            message = requestDebugShape?.let { "$readable\nREQUEST=$it" } ?: readable
        )
    }

    private companion object {
        const val INCOMPLETE_STREAM_MESSAGE = "Поток xAI завершился до получения полного ответа. Попробуйте ещё раз."
        const val VIDEO_POLL_INTERVAL_MS = 5_000L
        const val X_GROK_CONV_ID_HEADER = "x-grok-conv-id"
        val VIDEO_POLL_TIMEOUT_MS = 15.minutes.inWholeMilliseconds
    }
}

class XaiApiException(
    val statusCode: Int,
    override val message: String,
    cause: Throwable? = null
) : Exception(message, cause)
