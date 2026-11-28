package io.github.jonassjoh.kronaby.android.ha

import android.content.Context
import io.github.jonassjoh.kronaby.android.net.SharedHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Fork: direct Home Assistant access with a long-lived access token (HA profile → Security). Service calls for
 * actions and numeric states for dials. Shared by all watches.
 */
class HomeAssistant(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("home-assistant", Context.MODE_PRIVATE)

    val url: String get() = preferences.getString(URL, "").orEmpty().trimEnd('/')
    val token: String get() = preferences.getString(TOKEN, "").orEmpty()
    val configured: Boolean get() = url.startsWith("http") && token.isNotBlank()

    fun save(url: String, token: String) {
        preferences.edit().putString(URL, url.trim()).putString(TOKEN, token.trim()).apply()
    }

    private fun request(path: String) = Request.Builder().url("$url$path").header("Authorization", "Bearer $token")

    /** GET /api/ → true when URL and token work. */
    suspend fun test(): Boolean = withContext(Dispatchers.IO) {
        runCatching { client.newCall(request("/api/").build()).execute().use { it.isSuccessful } }.getOrDefault(false)
    }

    /** POST /api/services/<domain>/<service> with entity_id and optional extra JSON data. */
    suspend fun callService(service: String, entityId: String, data: String): Boolean = withContext(Dispatchers.IO) {
        val (domain, name) = service.split('.', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] }
            ?: return@withContext false
        val body = runCatching { if (data.isBlank()) JSONObject() else JSONObject(data) }.getOrNull()
            ?: return@withContext false
        if (entityId.isNotBlank()) body.put("entity_id", entityId)
        runCatching {
            client.newCall(
                request("/api/services/$domain/$name")
                    .post(body.toString().toRequestBody("application/json".toMediaType())).build(),
            ).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    /** The numeric state of one entity, or null (unknown, unavailable or not a number). */
    suspend fun numericState(entityId: String): Double? = withContext(Dispatchers.IO) {
        runCatching {
            client.newCall(request("/api/states/$entityId").build()).execute().use { response ->
                if (!response.isSuccessful) return@use null
                JSONObject(response.body.string()).optString("state").toDoubleOrNull()
            }
        }.getOrNull()
    }

    /** Entity IDs with friendly names whose ID or name contains [query]. */
    suspend fun search(query: String): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            client.newCall(request("/api/states").build()).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val array = JSONArray(response.body.string())
                (0 until array.length()).map { array.getJSONObject(it) }.map { entity ->
                    val id = entity.optString("entity_id")
                    id to entity.optJSONObject("attributes")?.optString("friendly_name").orEmpty().ifBlank { id }
                }.filter { (id, name) -> id.contains(query, true) || name.contains(query, true) }
                    .sortedBy { it.first }.take(MAX_RESULTS)
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val URL = "url"
        private const val TOKEN = "token"
        private const val MAX_RESULTS = 30

        // One client for every action copy, dial and watch slot; built on the first request, not at start-up.
        private val client: OkHttpClient by lazy {
            SharedHttp.client.newBuilder().callTimeout(15, TimeUnit.SECONDS).build()
        }
    }
}
