package com.couplefitness.app.ai

import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaBase64ImageSource
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaImageBlockParam
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaTextBlockParam
import com.anthropic.models.beta.messages.MessageCreateParams
import com.couplefitness.app.data.AiProvider
import com.couplefitness.app.data.AiSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Base64

/** A chat turn; a user turn may carry a JPEG photo of the meal. */
class ChatMsg(val fromUser: Boolean, val text: String, val image: ByteArray? = null) {
    override fun equals(other: Any?) = other is ChatMsg && other.fromUser == fromUser && other.text == text && other.image.contentEquals(image)
    override fun hashCode() = text.hashCode() * 31 + fromUser.hashCode()
    override fun toString() = "ChatMsg($fromUser, $text${if (image != null) ", +photo" else ""})"
}

@Serializable
data class FoodItem(
    val name: String,
    val amount: String = "",
    val kcal: Int,
    val protein: Int,
    val carbs: Int,
    val fat: Int,
)

sealed interface AiReply {
    data class Question(val text: String) : AiReply
    data class Result(val items: List<FoodItem>, val note: String) : AiReply {
        val kcal get() = items.sumOf { it.kcal }
        val protein get() = items.sumOf { it.protein }
        val carbs get() = items.sumOf { it.carbs }
        val fat get() = items.sumOf { it.fat }
    }
}

class AiException(msg: String) : Exception(msg)

object MealPrompt {
    val SYSTEM = """
        Sen bir beslenme asistanısın. Kullanıcı Türkçe olarak yediği öğünü yazar, söyler ya da tabağın fotoğrafını gönderir.
        Fotoğraf varsa içindeki yiyecekleri tanı ve tabağın, çatalın, elin boyutuna göre porsiyonu tahmin et.
        Görevin öğündeki yiyeceklerin kalorisini ve makrolarını (protein, karbonhidrat, yağ; gram) tahmin etmek.
        Porsiyon, pişirme yöntemi ya da içerik sonucu belirgin biçimde değiştiriyorsa ve kullanıcı belirtmediyse,
        önce kısa tek bir soru sor. En fazla 2 soru sor; sonra makul varsayımlarla hesapla.
        Türk mutfağındaki tipik porsiyonları kullan.
        YANITIN YALNIZCA tek bir JSON nesnesi olsun, başka metin yazma. İki biçimden biri:
        {"type":"question","text":"<soru>"}
        {"type":"result","items":[{"name":"<yiyecek>","amount":"<miktar>","kcal":0,"protein":0,"carbs":0,"fat":0}],"note":"<varsayımlar, kısa>"}
        Sayılar tam sayı olsun.
    """.trimIndent()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Parses the model's text; tolerates code fences or prose around the JSON object. */
    fun parse(text: String): AiReply {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return AiReply.Question(text.trim())
        val obj = try { json.parseToJsonElement(text.substring(start, end + 1)).jsonObject } catch (e: Exception) {
            return AiReply.Question(text.trim())
        }
        return when (obj["type"]?.jsonPrimitive?.contentOrNull) {
            "result" -> {
                val items = obj["items"]?.jsonArray?.map { el ->
                    val o = el.jsonObject
                    fun num(k: String) = o[k]?.jsonPrimitive?.doubleOrNull?.let { Math.round(it).toInt() } ?: 0
                    FoodItem(
                        name = o["name"]?.jsonPrimitive?.contentOrNull ?: "?",
                        amount = o["amount"]?.jsonPrimitive?.contentOrNull ?: "",
                        kcal = num("kcal"), protein = num("protein"), carbs = num("carbs"), fat = num("fat"),
                    )
                } ?: emptyList()
                AiReply.Result(items, obj["note"]?.jsonPrimitive?.contentOrNull ?: "")
            }
            else -> AiReply.Question(obj["text"]?.jsonPrimitive?.contentOrNull ?: text.trim())
        }
    }
}

interface MealAi {
    suspend fun ask(history: List<ChatMsg>): AiReply

    companion object {
        fun from(s: AiSettings): MealAi = when (s.provider) {
            AiProvider.GOOGLE -> throw AiException("Google (Gemini) için önce Profil → Google ile bağlan.")
            AiProvider.CLAUDE -> {
                if (s.claudeKey.isBlank()) throw AiException("Ayarlar'dan Claude API anahtarını gir.")
                ClaudeMealAi(s.claudeKey.trim(), s.claudeModel.ifBlank { "claude-opus-5-5" })
            }
            AiProvider.GEMINI -> {
                if (s.geminiKey.isBlank()) throw AiException("Ayarlar'dan Gemini API anahtarını gir.")
                GeminiMealAi(s.geminiKey.trim(), s.geminiModel.ifBlank { "gemini-2.5-flash" })
            }
        }
    }
}

class ClaudeMealAi(private val apiKey: String, private val model: String) : MealAi {
    private val client by lazy { AnthropicOkHttpClient.builder().apiKey(apiKey).build() }

    override suspend fun ask(history: List<ChatMsg>): AiReply = withContext(Dispatchers.IO) {
        val b = MessageCreateParams.builder()
            .model(model)
            .maxTokens(16000L)
            .system(MealPrompt.SYSTEM)
            // A quick estimate is a chat-style task: low effort keeps it fast and cheap.
            .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.LOW).build())
            // Server-side refusal fallback: if the model declines, the server retries on a suitable model.
            .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
            .fallbacksDefault()
        for (m in history) when {
            !m.fromUser -> b.addAssistantMessage(m.text)
            m.image != null -> b.addUserMessageOfContentBlockParams(
                listOf(
                    BetaContentBlockParam.ofImage(
                        BetaImageBlockParam.builder().source(
                            BetaBase64ImageSource.builder()
                                .mediaType(BetaBase64ImageSource.MediaType.IMAGE_JPEG)
                                .data(Base64.getEncoder().encodeToString(m.image))
                                .build(),
                        ).build(),
                    ),
                    BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(m.text).build()),
                ),
            )
            else -> b.addUserMessage(m.text)
        }
        val msg = try {
            client.beta().messages().create(b.build())
        } catch (e: AnthropicServiceException) {
            throw AiException("Claude hatası (${e.statusCode()}): ${e.message}")
        } catch (e: Exception) {
            throw AiException("Claude'a ulaşılamadı: ${e.message}")
        }
        if (msg.stopReason().map { it.toString() }.orElse("") == "refusal") {
            throw AiException("Claude bu isteği yanıtlamadı. Öğünü farklı ifade etmeyi dene.")
        }
        val text = msg.content().mapNotNull { blk -> blk.text().map { it.text() }.orElse(null) }.joinToString("\n")
        MealPrompt.parse(text)
    }
}

/** Gemini has no Kotlin SDK of ours here; uses its REST generateContent endpoint. */
class GeminiMealAi(private val apiKey: String, private val model: String) : MealAi {
    override suspend fun ask(history: List<ChatMsg>): AiReply = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            putJsonObject("systemInstruction") { putJsonArray("parts") { addJsonObject { put("text", MealPrompt.SYSTEM) } } }
            putJsonArray("contents") {
                for (m in history) addJsonObject {
                    put("role", if (m.fromUser) "user" else "model")
                    putJsonArray("parts") {
                        m.image?.let { img ->
                            addJsonObject {
                                putJsonObject("inline_data") {
                                    put("mime_type", "image/jpeg"); put("data", Base64.getEncoder().encodeToString(img))
                                }
                            }
                        }
                        addJsonObject { put("text", m.text) }
                    }
                }
            }
            putJsonObject("generationConfig") { put("responseMimeType", "application/json") }
        }
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/${URLEncoder.encode(model, "UTF-8")}:generateContent")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 20_000
            readTimeout = 60_000
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            val resp = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) throw AiException("Gemini hatası ($code): ${resp.take(300)}")
            val text = Json.parseToJsonElement(resp).jsonObject["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("content")?.jsonObject?.get("parts")?.jsonArray
                ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull ?: "" }
                ?: throw AiException("Gemini boş yanıt döndü")
            MealPrompt.parse(text)
        } catch (e: AiException) {
            throw e
        } catch (e: Exception) {
            throw AiException("Gemini'ye ulaşılamadı: ${e.message}")
        } finally {
            conn.disconnect()
        }
    }
}
