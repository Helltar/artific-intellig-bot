package com.helltar.aibot.database.dao

import com.helltar.aibot.database.Database.dbTransaction
import com.helltar.aibot.database.tables.SettingsTable
import com.helltar.aibot.database.utcNow
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.upsert
import java.util.concurrent.ConcurrentHashMap

class ConfigurationsDao {

    private companion object {
        const val KEY_CHAT_MODEL = "chat_model"
        const val KEY_IMAGE_GEN_MODEL = "image_gen_model"
        const val KEY_REASONING_EFFORT = "reasoning_effort"
        const val KEY_SLOWMODE_MAX_USAGE_COUNT = "global_slowmode_max_usage_count"
        const val DEFAULT_CHAT_MODEL = "gpt-6.2-sol"
        const val DEFAULT_IMAGE_GEN_MODEL = "gpt-image-2.6-flare"
        const val DEFAULT_REASONING_EFFORT = "low"
        const val NULL_MARKER = "<NULL>"
    }

    private val cache = ConcurrentHashMap<String, String>()

    suspend fun slowmodeMaxUsageCount(): Int =
        getCached(KEY_SLOWMODE_MAX_USAGE_COUNT)?.toIntOrNull()?.coerceAtLeast(1) ?: 10 // up to 1.2.0 a zero could be saved

    suspend fun updateSlowmodeMaxUsageCount(newMax: Int) =
        setAndCache(KEY_SLOWMODE_MAX_USAGE_COUNT, newMax)

    suspend fun chatModel(): String =
        getCached(KEY_CHAT_MODEL) ?: DEFAULT_CHAT_MODEL

    suspend fun updateChatModel(model: String) =
        setAndCache(KEY_CHAT_MODEL, model)

    suspend fun imageGenModel(): String =
        getCached(KEY_IMAGE_GEN_MODEL) ?: DEFAULT_IMAGE_GEN_MODEL

    suspend fun updateImageGenModel(model: String) =
        setAndCache(KEY_IMAGE_GEN_MODEL, model)

    // ReasoningEffort.MODEL_DEFAULT leaves it to the model
    suspend fun reasoningEffort(): String =
        getCached(KEY_REASONING_EFFORT) ?: DEFAULT_REASONING_EFFORT

    suspend fun updateReasoningEffort(effort: String) =
        setAndCache(KEY_REASONING_EFFORT, effort)

    private suspend fun getCached(key: String): String? =
        when (val cached = cache[key]) {
            null -> {
                val value = getConfigValue(key)
                cache.putIfAbsent(key, value ?: NULL_MARKER) // a value set in the meantime is newer
                value
            }

            NULL_MARKER -> null
            else -> cached
        }

    private suspend fun setAndCache(key: String, value: Any) {
        setConfiguration(key, value.toString())
        cache[key] = value.toString()
    }

    private suspend fun getConfigValue(key: String): String? = dbTransaction {
        SettingsTable
            .select(SettingsTable.value)
            .where { SettingsTable.key eq key }
            .singleOrNull()
            ?.getOrNull(SettingsTable.value)
    }

    // one statement for both cases: insert ... on conflict (key) do update, keeping the created_at of the first insert
    private suspend fun setConfiguration(key: String, value: String) {
        dbTransaction {
            SettingsTable.upsert(onUpdateExclude = listOf(SettingsTable.createdAt)) {
                it[this.key] = key
                it[this.value] = value
                it[updatedAt] = utcNow()
            }
        }
    }
}

val configurationsDao = ConfigurationsDao()
