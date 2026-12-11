package br.com.semaforo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Cliente REST simples do Supabase. Usa somente a chave anon/public e token da sessão.
 * Nunca coloque a service_role key no aplicativo Android.
 */
object SupabaseRepository {
    private const val PREFS = "rotalucro_supabase"

    data class Session(val userId: String, val accessToken: String)

    fun configured(ctx: Context): Boolean {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return p.getString("url", "").orEmpty().startsWith("https://") &&
            p.getString("anon", "").orEmpty().isNotBlank()
    }

    fun saveConfig(ctx: Context, url: String, anon: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("url", url.trim().trimEnd('/'))
            .putString("anon", anon.trim())
            .apply()
    }

    fun config(ctx: Context): Pair<String, String> {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return (p.getString("url", "") ?: "") to (p.getString("anon", "") ?: "")
    }

    fun session(ctx: Context): Session? {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = p.getString("user_id", null) ?: return null
        val token = p.getString("access_token", null) ?: return null
        return Session(id, token)
    }

    fun signInAnonymously(ctx: Context): Session {
        val (base, key) = config(ctx)
        require(base.startsWith("https://") && key.isNotBlank()) { "Configure a URL e a chave pública do Supabase." }
        val old = session(ctx)
        if (old != null) return old
        val response = request(base + "/auth/v1/signup", "POST", key, null, JSONObject().put("data", JSONObject()).toString())
        val json = JSONObject(response)
        val user = json.optJSONObject("user") ?: json
        val id = user.optString("id")
        val token = json.optString("access_token")
        require(id.isNotBlank() && token.isNotBlank()) { "Supabase não retornou uma sessão. Verifique se o login anônimo está ativado." }
        val s = Session(id, token)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("user_id", id).putString("access_token", token).apply()
        return s
    }

    fun listEntries(ctx: Context, fromIso: String? = null): JSONArray {
        val (base, key) = config(ctx)
        val s = session(ctx) ?: signInAnonymously(ctx)
        val filter = if (fromIso.isNullOrBlank()) "" else "&occurred_at=gte." + URLEncoder.encode(fromIso, "UTF-8")
        val result = request(
            "$base/rest/v1/ledger_entries?select=id,type,category,amount,note,occurred_at$filter&order=occurred_at.desc",
            "GET", key, s.accessToken, null
        )
        return JSONArray(result)
    }

    fun insertEntry(ctx: Context, type: String, category: String, amount: Double, note: String?) {
        val (base, key) = config(ctx)
        val s = session(ctx) ?: signInAnonymously(ctx)
        val body = JSONObject()
            .put("user_id", s.userId)
            .put("type", type)
            .put("category", category)
            .put("amount", amount)
        if (!note.isNullOrBlank()) body.put("note", note)
        request("$base/rest/v1/ledger_entries", "POST", key, s.accessToken, body.toString(), "return=minimal")
    }

    fun testConnection(ctx: Context): String {
        signInAnonymously(ctx)
        listEntries(ctx)
        return "Conexão com Supabase funcionando."
    }

    private fun request(
        endpoint: String,
        method: String,
        anonKey: String,
        bearer: String?,
        body: String?,
        prefer: String? = null
    ): String {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("apikey", anonKey)
            setRequestProperty("Authorization", "Bearer ${bearer ?: anonKey}")
            setRequestProperty("Content-Type", "application/json")
            if (prefer != null) setRequestProperty("Prefer", prefer)
            if (body != null) doOutput = true
        }
        try {
            if (body != null) conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { input -> BufferedReader(InputStreamReader(input)).readText() }.orEmpty()
            if (code !in 200..299) {
                val detail = try { JSONObject(text).optString("message", text) } catch (_: Exception) { text }
                throw IllegalStateException("Supabase ($code): $detail")
            }
            return text
        } finally {
            conn.disconnect()
        }
    }
}
