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
        aplicarVisibilidade()
    }

    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
        if (key == "mostrarBotao") aplicarVisibilidade()
    }

    private fun aplicarVisibilidade() {
        if (Config.load(this).mostrarBotao) overlay?.show() else overlay?.hide()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg !in RideParser.APPS) return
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
            val app = RideParser.APPS[raiz.packageName?.toString()] ?: continue
            val textos = ArrayList<String>()
            coletar(raiz, textos, 0)
            val oferta = RideParser.parse(textos, app) ?: continue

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
        // Guarda e envia para o RotaLucro
        Config.prefs(this).edit().putString("ultimaCorrida", WebBridge.toJson(a).toString()).apply()
        if (Config.load(this).preencherSite) MainActivity.atual?.enviarCorrida(a)

        handler.post {
            if (Config.load(this).mostrarBotao) overlay?.show()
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
