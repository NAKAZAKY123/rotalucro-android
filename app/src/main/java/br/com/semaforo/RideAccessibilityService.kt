package br.com.semaforo

import android.accessibilityservice.AccessibilityService
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import java.util.Locale

/**
 * Lê a tela da Uber / 99 / inDrive quando toca uma corrida,
 * calcula e mostra o semáforo no botão flutuante (e fala).
 */
class RideAccessibilityService : AccessibilityService(),
    SharedPreferences.OnSharedPreferenceChangeListener {

    private val handler = Handler(Looper.getMainLooper())
    private var overlay: FloatingView? = null
    private var tts: TextToSpeech? = null
    private var ttsOk = false
    private var agendado = false
    private var ultimaAssinatura = ""
    private var ultimaHora = 0L
    private var ultimoDiag = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        overlay = FloatingView(this, wm) {
            Config.load(this).copy(mostrarBotao = false).save(this)
        }
        Config.prefs(this).registerOnSharedPreferenceChangeListener(this)
        tts = TextToSpeech(this) { st ->
            if (st == TextToSpeech.SUCCESS) {
                tts?.language = Locale.forLanguageTag("pt-BR"); ttsOk = true
            }
        }
        Diag.conectou(this)
        aplicarVisibilidade()
        Toast.makeText(this, "🚦 Semáforo do RotaLucro ligado", Toast.LENGTH_LONG).show()
    }

    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
        if (key == "mostrarBotao") aplicarVisibilidade()
    }

    private fun aplicarVisibilidade() {
        if (Config.load(this).mostrarBotao) mostrarBotao() else overlay?.hide()
    }

    /** Coloca o botão na tela e registra no diagnóstico. */
    fun mostrarBotao(): String {
        val r = overlay?.show() ?: "ERRO: serviço sem botão"
        Diag.botao(this, r)
        if (r.startsWith("ERRO")) {
            Toast.makeText(this, "RotaLucro: não consegui mostrar o botão. Abra Ajustes > Diagnóstico.", Toast.LENGTH_LONG).show()
        }
        return r
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (RideParser.appDe(pkg) == null) return
        val t = SystemClock.elapsedRealtime()
        if (t - ultimoDiag > 3000) { ultimoDiag = t; Diag.evento(this, pkg) }
        // Junta vários eventos seguidos em uma única leitura
        if (!agendado) {
            agendado = true
            handler.postDelayed({ agendado = false; lerTela() }, 350)
        }
    }

    private fun lerTela() {
        val raizes = mutableListOf<AccessibilityNodeInfo>()
        try { windows.mapNotNullTo(raizes) { it.root } } catch (_: Exception) {}
        if (raizes.isEmpty()) rootInActiveWindow?.let { raizes += it }

        for (raiz in raizes) {
            val pkg = raiz.packageName?.toString()
            val app = RideParser.appDe(pkg) ?: continue
            val textos = ArrayList<String>()
            coletar(raiz, textos, 0)
            val oferta = RideParser.parse(textos, app)
            Diag.leitura(this, pkg ?: "?", textos,
                if (oferta == null) "não reconheceu corrida nesta tela"
                else "corrida: R$ ${RideEvaluator.fmt(oferta.price)} • ${RideEvaluator.fmt(oferta.km)} km • ${oferta.minutes.toInt()} min")
            if (oferta == null) continue

            val agora = SystemClock.elapsedRealtime()
            val ass = oferta.signature()
            if (ass == ultimaAssinatura && agora - ultimaHora < 60_000) return
            ultimaAssinatura = ass; ultimaHora = agora

            mostrar(RideEvaluator.evaluate(oferta, Config.load(this)))
            return
        }
    }

    private fun coletar(n: AccessibilityNodeInfo?, out: MutableList<String>, prof: Int) {
        if (n == null || prof > 40) return
        val t = n.text?.toString()
        when {
            !t.isNullOrBlank() -> out += t
            n.childCount == 0 -> n.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { out += it }
        }
        for (i in 0 until n.childCount) coletar(n.getChild(i), out, prof + 1)
    }

    fun mostrar(a: Analysis) {
        // Guarda a análise no histórico local sem contabilizar a oferta como ganho recebido.
        RideOfferStore.save(this, a)
        Config.prefs(this).edit().putString("ultimaCorrida", WebBridge.toJson(a).toString()).apply()
        if (Config.load(this).preencherSite) MainActivity.atual?.enviarCorrida(a)

        handler.post {
            if (Config.load(this).mostrarBotao) mostrarBotao()
            overlay?.showAnalysis(a)
            if (Config.load(this).falar && ttsOk) {
                tts?.speak(RideEvaluator.speech(a), TextToSpeech.QUEUE_FLUSH, null, "semaforo")
            }
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        Config.prefs(this).unregisterOnSharedPreferenceChangeListener(this)
        overlay?.hide()
        tts?.shutdown()
        super.onDestroy()
    }

    companion object {
        @Volatile var instance: RideAccessibilityService? = null
    }
}
