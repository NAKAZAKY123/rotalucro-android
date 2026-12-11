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
    private const val REFRESH_MARGIN_MS = 60_000L

    data class Session(val userId: String, val accessToken: String)

    fun configured(ctx: Context): Boolean {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return p.getString("url", "").orEmpty().startsWith("https://") &&
            p.getString("anon", "").orEmpty().isNotBlank()
    }

    fun saveConfig(ctx: Context, url: String, anon: String) {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val cleanUrl = url.trim().trimEnd('/')
        val cleanAnon = anon.trim()
        val changed = prefs.getString("url", "") != cleanUrl ||
            prefs.getString("anon", "") != cleanAnon
        val edit = prefs.edit().putString("url", cleanUrl).putString("anon", cleanAnon)
        if (changed) {
            edit.remove("user_id").remove("access_token")
                .remove("refresh_token").remove("expires_at")
        }
        edit.apply()
    }

    fun config(ctx: Context): Pair<String, String> {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return (p.getString("url", "") ?: "") to (p.getString("anon", "") ?: "")
    }

    /** Renova o token antes de expirar. Não cria outro usuário silenciosamente. */
    fun session(ctx: Context): Session? {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = prefs.getString("user_id", null) ?: return null
        val token = prefs.getString("access_token", null) ?: return null
        val expiresAt = prefs.getLong("expires_at", 0L)
        if (expiresAt > System.currentTimeMillis() + REFRESH_MARGIN_MS) {
            return Session(id, token)
        }
        val refreshToken = prefs.getString("refresh_token", null)
        require(!refreshToken.isNullOrBlank()) {
            "A sessão salva é antiga e não possui token de renovação. Salve novamente a configuração do Supabase para autenticar."
        }
        return refreshSession(ctx, refreshToken)
    }

    private fun refreshSession(ctx: Context, refreshToken: String): Session {
        val (base, key) = config(ctx)
        val response = request(
            "$base/auth/v1/token?grant_type=refresh_token",
            "POST", key, null,
            JSONObject().put("refresh_token", refreshToken).toString()
        )
        return saveSession(ctx, JSONObject(response))
    }

    private fun saveSession(ctx: Context, json: JSONObject): Session {
        val user = json.optJSONObject("user") ?: json
        val id = user.optString("id")
        val token = json.optString("access_token")
        val refreshToken = json.optString("refresh_token")
        val expiresIn = json.optLong("expires_in", 3600L)
        require(id.isNotBlank() && token.isNotBlank()) {
            "Supabase não retornou uma sessão válida."
        }
        val expiresAt = System.currentTimeMillis() + expiresIn.coerceAtLeast(60L) * 1000L
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("user_id", id)
            .putString("access_token", token)
            .putString("refresh_token", refreshToken)
            .putLong("expires_at", expiresAt)
            .apply()
        return Session(id, token)
    }

    fun signInAnonymously(ctx: Context): Session {
        val (base, key) = config(ctx)
        require(base.startsWith("https://") && key.isNotBlank()) {
            "Configure a URL e a chave pública do Supabase."
        }
        val old = session(ctx)
        if (old != null) return old
        val response = request(
            "$base/auth/v1/signup", "POST", key, null,
            JSONObject().put("data", JSONObject()).toString()
        )
        return saveSession(ctx, JSONObject(response))
    }

    fun listEntries(ctx: Context, fromIso: String? = null): JSONArray {
        val (base, key) = config(ctx)
        val s = session(ctx) ?: signInAnonymously(ctx)
        val filter = if (fromIso.isNullOrBlank()) "" else
            "&occurred_at=gte." + URLEncoder.encode(fromIso, "UTF-8")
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
            if (body != null) conn.outputStream.use {
                it.write(body.toByteArray(StandardCharsets.UTF_8))
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { input ->
                BufferedReader(InputStreamReader(input)).readText()
            }.orEmpty()
            if (code !in 200..299) {
                val detail = try {
                    val error = JSONObject(text)
                    error.optString("message").ifBlank { error.optString("msg", text) }
                } catch (_: Exception) { text }
                throw IllegalStateException("Supabase ($code): $detail")
            }
            return text
        } finally {
            conn.disconnect()
        }
    }
}
