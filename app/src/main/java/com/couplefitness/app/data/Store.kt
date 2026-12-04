package com.couplefitness.app.data

import kotlinx.serialization.json.Json
import java.io.File

/** Persists the whole [AppState] as one JSON file in app-private storage. */
class Store(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun load(): AppState = try {
        if (file.exists()) json.decodeFromString(AppState.serializer(), file.readText()) else AppState()
    } catch (e: Exception) {
        // Keep the broken file for inspection instead of silently overwriting it.
        file.copyTo(File(file.parentFile, file.name + ".broken"), overwrite = true)
        AppState()
    }

    fun save(state: AppState) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(json.encodeToString(AppState.serializer(), state))
        tmp.renameTo(file)
    }
}
