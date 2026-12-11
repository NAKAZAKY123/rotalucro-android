package br.com.semaforo

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.webkit.GeolocationPermissions
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Tela principal: abre o RotaLucro dentro do app e liga ele ao semáforo nativo.
 */
class MainActivity : Activity() {

    private lateinit var web: WebView
    private lateinit var aviso: TextView
    private lateinit var erro: TextView
    private var geoCallback: Pair<String, GeolocationPermissions.Callback>? = null

    private val ponteJs by lazy { assets.open("ponte.js").bufferedReader().use { it.readText() } }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = 0xFF0B0F0E.toInt()
        val dp = resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()

        aviso = TextView(this).apply {
            text = "🚦 Semáforo desligado — toque aqui para ativar a leitura das corridas"
            setTextColor(0xFFFFFFFF.toInt()); setBackgroundColor(0xFFC62828.toInt())
            typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setPadding(px(12), px(8), px(12), px(8)); textSize = 13f
            setOnClickListener { startActivity(Intent(this@MainActivity, ConfigActivity::class.java)) }
        }
        erro = TextView(this).apply {
            text = "Sem internet para abrir o RotaLucro.\nToque para tentar de novo.\n\n" +
                "O semáforo continua funcionando com as últimas metas salvas."
            setTextColor(0xFFFFFFFF.toInt()); gravity = Gravity.CENTER; textSize = 16f
            setPadding(px(24), px(24), px(24), px(24)); visibility = View.GONE
            setOnClickListener { visibility = View.GONE; web.visibility = View.VISIBLE; web.reload() }
        }

        web = WebView(this).apply {
            setBackgroundColor(0xFF0B0F0E.toInt())
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true      // mantém os dados do RotaLucro (localStorage)
            settings.databaseEnabled = true
            settings.setGeolocationEnabled(true)   // clima
            settings.mediaPlaybackRequiresUserGesture = false
            addJavascriptInterface(WebBridge(this@MainActivity), "RotaLucroNativo")
            webViewClient = Cliente()
            webChromeClient = Chrome()
        }

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF0B0F0E.toInt())
            addView(aviso)
            addView(erro, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        })

        if (savedInstanceState != null) web.restoreState(savedInstanceState) else web.loadUrl(SITE)
        atual = this
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out); web.saveState(out)
    }

    override fun onResume() {
        super.onResume()
        atual = this
        if (RideAccessibilityService.instance != null) {
            aviso.text = "🚦 Semáforo ligado  •  toque para Ajustes e Diagnóstico"
            aviso.setBackgroundColor(0xFF1B5E20.toInt())
        } else {
            aviso.text = "🚦 Semáforo desligado — toque aqui para ativar a leitura das corridas"
            aviso.setBackgroundColor(0xFFC62828.toInt())
        }
        web.evaluateJavascript("window.__rotaPonteSync && window.__rotaPonteSync()", null)
    }

    override fun onDestroy() {
        if (atual === this) atual = null
        web.destroy()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else @Suppress("DEPRECATION") super.onBackPressed()
    }

    /** Chamado pelo serviço quando lê uma corrida: joga no Semáforo do site. */
    fun enviarCorrida(a: Analysis) {
        val json = WebBridge.toJson(a).toString()
        runOnUiThread {
            web.evaluateJavascript("window.__rotaCorrida && window.__rotaCorrida($json)", null)
        }
    }

    private inner class Cliente : WebViewClient() {
        override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
            val u = r.url
            if (u.host == HOST) return false
            // Links de eventos, WhatsApp etc. abrem fora
            try { startActivity(Intent(Intent.ACTION_VIEW, u)) } catch (_: Exception) {}
            return true
        }

        override fun onPageFinished(v: WebView, url: String) {
            v.evaluateJavascript(ponteJs, null)
        }

        override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
            if (r.isForMainFrame) { v.visibility = View.GONE; erro.visibility = View.VISIBLE }
        }
    }

    private inner class Chrome : WebChromeClient() {
        override fun onGeolocationPermissionsShowPrompt(
            origin: String, cb: GeolocationPermissions.Callback
        ) {
            if (temLocalizacao()) { cb.invoke(origin, true, false); return }
            geoCallback = origin to cb
            if (Build.VERSION.SDK_INT >= 23) requestPermissions(
                arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 10
            )
        }
    }

    private fun temLocalizacao() = Build.VERSION.SDK_INT < 23 ||
        checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) {
        geoCallback?.let { (o, cb) -> cb.invoke(o, temLocalizacao(), false) }
        geoCallback = null
    }

    companion object {
        const val SITE = "https://rotalucro-rotapro1.vercel.app/"
        val HOST: String = Uri.parse(SITE).host!!
        @Volatile var atual: MainActivity? = null

        fun abrir(ctx: android.content.Context) {
            ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            ))
        }
    }
}
