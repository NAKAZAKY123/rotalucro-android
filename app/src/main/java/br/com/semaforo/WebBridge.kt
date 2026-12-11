package br.com.semaforo

import android.content.Intent
import android.provider.Settings
import android.webkit.JavascriptInterface
import org.json.JSONObject

/**
 * Ponte entre o site RotaLucro (dentro do app) e o semáforo nativo.
 * No JavaScript do site ela aparece como `window.RotaLucroNativo`.
 */
class WebBridge(private val act: MainActivity) {

    /** O site recebe true quando está rodando dentro do app Android. */
    @JavascriptInterface
    fun disponivel(): Boolean = true

    /**
     * O site manda as metas e custos (JSON). Campos aceitos:
     * custoKm, metaKm, metaHora, minValor, minNota, minLucro, falar, mostrarBotao
     */
    @JavascriptInterface
    fun salvarConfig(json: String) {
        val j = try { JSONObject(json) } catch (_: Exception) { return }
        fun d(k: String, atual: Double) =
            if (j.has(k)) j.optDouble(k).takeIf { !it.isNaN() && it >= 0 } ?: atual else atual
        fun b(k: String, atual: Boolean) = if (j.has(k)) j.optBoolean(k, atual) else atual

        val c = Config.load(act)
        val novo = c.copy(
            custoKm = d("custoKm", c.custoKm),
            minKm = d("metaKm", c.minKm),
            minHora = d("metaHora", c.minHora),
            minValor = d("minValor", c.minValor),
            minNota = d("minNota", c.minNota),
            minLucro = d("minLucro", c.minLucro),
            falar = b("falar", c.falar),
            mostrarBotao = b("mostrarBotao", c.mostrarBotao),
            sincronizadoSite = true
        )
        if (novo != c) novo.save(act)
    }

    /** Estado do semáforo nativo, para o site mostrar. */
    @JavascriptInterface
    fun status(): String = JSONObject()
        .put("acessibilidadeAtiva", RideAccessibilityService.instance != null)
        .put("versao", BuildConfigVersao)
        .put("ultimaCorrida", Config.prefs(act).getString("ultimaCorrida", null)?.let { JSONObject(it) })
        .toString()

    @JavascriptInterface
    fun abrirAcessibilidade() = act.runOnUiThread {
        act.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    @JavascriptInterface
    fun abrirAjustes() = act.runOnUiThread {
        act.startActivity(Intent(act, ConfigActivity::class.java))
    }

    companion object {
        const val BuildConfigVersao = "1.1"

        /** Corrida analisada no formato que o site recebe. */
        fun toJson(a: Analysis): JSONObject {
            val o = a.offer
            return JSONObject()
                .put("app", o.app)
                .put("valor", o.price)
                .put("km", o.km)
                .put("kmBusca", o.kmBusca)
                .put("kmViagem", o.kmViagem)
                .put("minutos", o.minutes)
                .put("minutosEstimados", o.minutesEstimated)
                .put("nota", o.rating ?: JSONObject.NULL)
                .put("porKm", a.perKm)
                .put("porHora", a.perHour)
                .put("custo", a.cost)
                .put("lucro", a.profit)
                .put("sinal", a.sinal.name.lowercase())   // verde | amarelo | vermelho
                .put("motivos", org.json.JSONArray(a.motivos))
                .put("quando", System.currentTimeMillis())
        }
    }
}
