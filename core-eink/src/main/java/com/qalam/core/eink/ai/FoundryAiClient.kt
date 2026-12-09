package com.qalam.core.eink.ai

import android.content.Context
import com.qalam.core.eink.net.CoreHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class ByoAiConfig(
    val enabled: Boolean = false,
    val endpointUrl: String = "",
    val modelOrDeployment: String = "",
    val apiKey: String = ""
) {
    val isConfigured: Boolean
        get() = enabled && endpointUrl.startsWith("http") && apiKey.isNotBlank()
}

class ByoAiConfigStore(context: Context) {
    private val prefs = context.getSharedPreferences("qalam_byo_ai_config", Context.MODE_PRIVATE)

    fun load(): ByoAiConfig = ByoAiConfig(
        enabled = prefs.getBoolean("enabled", false),
        endpointUrl = prefs.getString("endpoint_url", "") ?: "",
        modelOrDeployment = prefs.getString("model", "") ?: "",
        apiKey = prefs.getString("api_key", "") ?: ""
    )

    fun save(config: ByoAiConfig) {
        prefs.edit()
            .putBoolean("enabled", config.enabled)
            .putString("endpoint_url", config.endpointUrl.trim())
            .putString("model", config.modelOrDeployment.trim())
            .putString("api_key", config.apiKey.trim())
            .apply()
    }
}

/**
 * Optional local BYO AI client supporting Microsoft Foundry Models inference endpoints,
 * Azure OpenAI deployments, and any OpenAI-compatible /chat/completions endpoint.
 * Keys never leave the device except directly to the user's configured endpoint.
 */
object FoundryAiClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun chatCompletion(
        config: ByoAiConfig,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int = 450
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (!config.isConfigured) error("BYO AI endpoint is not configured")

            val url = normalizeEndpointUrl(config.endpointUrl, config.modelOrDeployment)
            val isAzureStyle = url.contains(".azure.com", ignoreCase = true) ||
                url.contains(".azure.ai", ignoreCase = true)

            val payload = JSONObject().apply {
                if (config.modelOrDeployment.isNotBlank() && !url.contains("/deployments/")) {
                    put("model", config.modelOrDeployment)
                }
                put("max_tokens", maxTokens)
                put("temperature", 0.3)
                put(
                    "messages",
                    JSONArray().apply {
                        put(JSONObject().put("role", "system").put("content", systemPrompt))
                        put(JSONObject().put("role", "user").put("content", userPrompt.take(10_000)))
                    }
                )
            }

            val reqBuilder = Request.Builder()
                .url(url)
                .header("Content-Type", "application/json")
                .header("User-Agent", CoreHttp.USER_AGENT)
                .post(payload.toString().toRequestBody(jsonMediaType))

            if (isAzureStyle) {
                reqBuilder.header("api-key", config.apiKey)
            } else {
                reqBuilder.header("Authorization", "Bearer ${config.apiKey}")
            }

            CoreHttp.client.newCall(reqBuilder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("AI HTTP ${resp.code}: ${body.take(140)}")
                }
                val root = JSONObject(body)
                val choices = root.optJSONArray("choices")
                val content = choices?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.trim()
                if (content.isNullOrBlank()) error("Empty completion content")
                content
            }
        }
    }

    fun normalizeEndpointUrl(rawEndpoint: String, deployment: String): String {
        val clean = rawEndpoint.trim().trimEnd('/')
        if (clean.contains("/chat/completions")) return clean
        return when {
            clean.contains(".openai.azure.com", ignoreCase = true) && deployment.isNotBlank() ->
                "$clean/openai/deployments/$deployment/chat/completions?api-version=2024-10-21"
            clean.contains(".services.ai.azure.com", ignoreCase = true) ->
                "$clean/models/chat/completions?api-version=2024-05-01-preview"
            else -> "$clean/v1/chat/completions"
        }
    }
}
