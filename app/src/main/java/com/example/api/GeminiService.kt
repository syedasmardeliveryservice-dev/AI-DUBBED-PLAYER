package com.example.api

import com.example.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Query

// --- Gemini Request / Response Data Classes (Moshi annotated) ---

@JsonClass(generateAdapter = true)
data class GeminiPart(
    @Json(name = "text") val text: String
)

@JsonClass(generateAdapter = true)
data class GeminiContent(
    @Json(name = "parts") val parts: List<GeminiPart>
)

@JsonClass(generateAdapter = true)
data class GeminiConfig(
    @Json(name = "temperature") val temperature: Float = 0.3f
)

@JsonClass(generateAdapter = true)
data class GeminiRequest(
    @Json(name = "contents") val contents: List<GeminiContent>,
    @Json(name = "generationConfig") val generationConfig: GeminiConfig? = GeminiConfig(),
    @Json(name = "systemInstruction") val systemInstruction: GeminiContent? = null
)

@JsonClass(generateAdapter = true)
data class GeminiCandidate(
    @Json(name = "content") val content: GeminiContent?
)

@JsonClass(generateAdapter = true)
data class GeminiResponse(
    @Json(name = "candidates") val candidates: List<GeminiCandidate>?
)

// --- Retrofit API Service ---

interface GeminiApiService {
    @POST("v1beta/models/gemini-3.5-flash:generateContent")
    suspend fun translateText(
        @Query("key") apiKey: String,
        @Body request: GeminiRequest
    ): GeminiResponse
}

// --- Retrofit Network Client ---

object GeminiClient {
    private const val BASE_URL = "https://generativelanguage.googleapis.com/"

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    val service: GeminiApiService by lazy {
        val retrofit = Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
        retrofit.create(GeminiApiService::class.java)
    }

    suspend fun translate(text: String, targetLanguage: String): String {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            return "[API Key missing in Secrets panel!]"
        }
        
        val systemInstruction = GeminiContent(
            parts = listOf(
                GeminiPart("You are an expert cinematic audio dubbing translator. Your task is to translate dialog lines into the requested target language. Respond ONLY with the direct text translation. Do not include quotes, comments, tags, or explanations. Keep the translated emotion, style, and natural flow matching the original.")
            )
        )
        
        val userPrompt = "Translate the following dialog/lyrics into target language '$targetLanguage':\n\n$text"
        
        val request = GeminiRequest(
            contents = listOf(
                GeminiContent(parts = listOf(GeminiPart(userPrompt)))
            ),
            generationConfig = GeminiConfig(temperature = 0.2f),
            systemInstruction = systemInstruction
        )
        
        return try {
            val response = service.translateText(apiKey, request)
            val translated = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            translated?.trim() ?: text
        } catch (e: Exception) {
            e.printStackTrace()
            "[Translation Error: ${e.localizedMessage ?: "timeout or rate limit"}]"
        }
    }
}
