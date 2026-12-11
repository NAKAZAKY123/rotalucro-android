package br.com.semaforo

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

/**
 * Activity principal do RotaLucro. A interface agora é composta por Views Android nativas;
 * não carrega mais o site dentro de WebView.
 */
class MainActivity : Activity() {
    private lateinit var dashboard: NativeDashboard
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(10, 12, 15)
        window.navigationBarColor = Color.rgb(10, 12, 15)

        dashboard = NativeDashboard(this)
        status = TextView(this).apply {
            text = "🚦 Verificando Semáforo..."
            gravity = Gravity.CENTER
            textSize = 12f
            setTextColor(Color.WHITE)
            setPadding(12, 12, 12, 12)
            setBackgroundColor(0xFFB71C1C.toInt())
            setOnClickListener {
                startActivity(Intent(this@MainActivity, ConfigActivity::class.java))
            }
        }
        val root = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            addView(status)
            addView(dashboard, android.widget.LinearLayout.LayoutParams(-1, 0, 1f))
        }
        setContentView(root)
        atual = this
    }

    override fun onResume() {
        super.onResume()
        atual = this
        if (!::status.isInitialized) return
        if (::dashboard.isInitialized) dashboard.atualizarDados()
        if (RideAccessibilityService.instance != null) {
            status.text = "🚦 SEMÁFORO ATIVO  •  toque para ajustes"
            status.setBackgroundColor(0xFF1B5E20.toInt())
        } else {
            status.text = "🚦 SEMÁFORO DESATIVADO  •  toque para ativar"
            status.setBackgroundColor(0xFFB71C1C.toInt())
        }
    }

    /** Recebe a análise feita pelo serviço de acessibilidade e atualiza o painel nativo. */
    fun enviarCorrida(a: Analysis) {
        runOnUiThread {
            if (::dashboard.isInitialized) dashboard.atualizarCorrida(a)
        }
    }

    override fun onDestroy() {
        if (atual === this) atual = null
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    companion object {
        @Volatile var atual: MainActivity? = null

        fun abrir(ctx: android.content.Context) {
            ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            ))
        }
    }
}
