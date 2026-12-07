package com.couplefitness.app.ai

import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig

/**
 * Gemini through Firebase AI Logic ("Gemini Developer API" backend, free tier on the Spark plan).
 * Calls go through the user's own Firebase project, so nobody has to create or paste an API key.
 */
class FirebaseMealAi(app: FirebaseApp, modelName: String) : MealAi {
    private val model = Firebase.ai(app, GenerativeBackend.googleAI()).generativeModel(
        modelName = modelName,
        generationConfig = generationConfig { responseMimeType = "application/json" },
        systemInstruction = content { text(MealPrompt.SYSTEM) },
    )

    override suspend fun ask(history: List<ChatMsg>): AiReply {
        val contents = history.map { m ->
            content(if (m.fromUser) "user" else "model") {
                m.image?.let { inlineData(it, "image/jpeg") }
                text(m.text)
            }
        }
        val text = try {
            model.generateContent(contents).text
        } catch (e: Exception) {
            throw AiException(
                "Gemini hatası: ${e.message?.take(200)}\nFirebase konsolunda AI Logic → Get started → Gemini Developer API etkin mi?",
            )
        }
        return MealPrompt.parse(text ?: throw AiException("Gemini boş yanıt döndü"))
    }
}
