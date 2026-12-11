package br.com.semaforo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Guarda localmente ofertas analisadas pelo copiloto.
 * Oferta analisada não é tratada como corrida concluída nem como ganho financeiro.
 */
object RideOfferStore {
    private const val PREFS = "rotalucro_offer_history"
    private const val KEY = "items"
    private const val LIMIT = 100

    @Synchronized
    fun save(context: Context, analysis: Analysis) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = try { JSONArray(prefs.getString(KEY, "[]")) } catch (_: Exception) { JSONArray() }
        val item = WebBridge.toJson(analysis).put("registradaEm", System.currentTimeMillis())
        val next = JSONArray()
        next.put(item)
        for (i in 0 until old.length().coerceAtMost(LIMIT - 1)) {
            next.put(old.getJSONObject(i))
        }
        prefs.edit().putString(KEY, next.toString()).apply()
    }

    fun list(context: Context): JSONArray {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]")
        return try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }
}
