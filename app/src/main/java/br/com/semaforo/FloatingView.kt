package br.com.semaforo

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.provider.Settings
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * Botão flutuante (bolinha do semáforo) que fica por cima do app de corrida.
 * - Arraste para mover
 * - Toque para abrir/fechar os detalhes
 * - Quando chega corrida nova ele muda de cor e abre sozinho
 */
class FloatingView(
    private val ctx: Context,
    private val wm: WindowManager,
    private val onOcultar: () -> Unit
) {
    private val dp = ctx.resources.displayMetrics.density
    private fun px(v: Int) = (v * dp).toInt()
    private val handler = Handler(Looper.getMainLooper())
    private val recolher = Runnable { panel.visibility = View.GONE; update() }

    private val bubbleBg = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(0xFF424242.toInt())
        setStroke(px(3), 0xFFFFFFFF.toInt())
    }

    private val bubble = TextView(ctx).apply {
        text = "🚦"
        textSize = 22f
        gravity = Gravity.CENTER
        setTextColor(0xFFFFFFFF.toInt())
        typeface = Typeface.DEFAULT_BOLD
        background = bubbleBg
        layoutParams = LinearLayout.LayoutParams(px(68), px(68))
        elevation = px(6).toFloat()
    }

    private val titulo = TextView(ctx).apply {
        textSize = 20f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(0xFFFFFFFF.toInt())
        gravity = Gravity.CENTER
        setPadding(px(8), px(6), px(8), px(6))
    }

    private val detalhes = TextView(ctx).apply {
        textSize = 15f
        setTextColor(0xFFFFFFFF.toInt())
        setLineSpacing(0f, 1.15f)
        setPadding(px(4), px(8), px(4), px(4))
        text = "Aguardando corrida…"
    }

    private val panel: LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(px(12), px(12), px(12), px(8))
        background = GradientDrawable().apply {
            cornerRadius = px(14).toFloat()
            setColor(0xEE1C1C1C.toInt())
        }
        layoutParams = LinearLayout.LayoutParams(px(250), LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = px(6) }
        visibility = View.GONE
        addView(titulo)
        addView(detalhes)
        addView(LinearLayout(ctx).apply {
            gravity = Gravity.END
            addView(Button(ctx).apply {
                text = "RotaLucro"
                setOnClickListener { panel.visibility = View.GONE; update(); MainActivity.abrir(ctx) }
            })
            addView(Button(ctx).apply {
                text = "Ocultar botão"
                setOnClickListener { onOcultar() }
            })
        })
    }

    private val root = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        addView(bubble)
        addView(panel)
    }

    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = px(8)
        y = px(180)
    }

    private var attached = false

    init {
        bubble.setOnTouchListener(object : View.OnTouchListener {
            var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        sx = params.x; sy = params.y; tx = e.rawX; ty = e.rawY; moved = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - tx; val dy = e.rawY - ty
                        if (abs(dx) > px(8) || abs(dy) > px(8)) moved = true
                        if (moved) {
                            params.x = sx + dx.toInt(); params.y = sy + dy.toInt(); update()
                        }
                    }
                    MotionEvent.ACTION_UP -> if (!moved) {
                        handler.removeCallbacks(recolher)
                        panel.visibility = if (panel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                        update()
                    }
                }
                return true
            }
        })
    }

    /** Mostra o botão. Tenta pela acessibilidade e, se falhar, pela permissão de sobreposição. */
    fun show(): String {
        if (attached) return "ok"
        val erro1 = try {
            wm.addView(root, params); attached = true
            return "ok (acessibilidade)"
        } catch (e: Exception) { e.javaClass.simpleName + ": " + e.message }

        val podeSobrepor = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx)
        if (podeSobrepor && Build.VERSION.SDK_INT >= 26) {
            try {
                params.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                val wm2 = ctx.applicationContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                wm2.addView(root, params); attached = true; wmAtual = wm2
                return "ok (sobreposição)"
            } catch (e: Exception) {
                params.type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                return "ERRO: $erro1 / ${e.javaClass.simpleName}: ${e.message}"
            }
        }
        return "ERRO: $erro1" + if (!podeSobrepor) " (sem permissão de sobreposição)" else ""
    }

    private var wmAtual: WindowManager = wm

    fun hide() {
        if (!attached) return
        try { wmAtual.removeView(root) } catch (_: Exception) {}
        attached = false
        wmAtual = wm
        params.type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
    }

    private fun update() {
        if (attached) try { wmAtual.updateViewLayout(root, params) } catch (_: Exception) {}
    }

    fun showAnalysis(a: Analysis) {
        val o = a.offer
        bubbleBg.setColor(a.sinal.cor)
        bubble.textSize = 13f
        bubble.text = RideEvaluator.fmt(a.perKm) + "\n/km"

        titulo.text = "${a.sinal.titulo} • ${o.app}"
        titulo.background = GradientDrawable().apply {
            cornerRadius = px(10).toFloat(); setColor(a.sinal.cor)
        }

        val tempo = "${o.minutes.toInt()} min" + if (o.minutesEstimated) " (estimado)" else ""
        val nota = o.rating?.let { RideEvaluator.fmt(it) + " ★" } ?: "não exibida"
        val sb = StringBuilder()
            .appendLine("Valor: ${RideEvaluator.brl(o.price)}")
            .appendLine("Distância: ${RideEvaluator.fmt(o.km)} km • $tempo")
            .appendLine("Por km: ${RideEvaluator.brl(a.perKm)}")
            .appendLine("Por hora: ${RideEvaluator.brl(a.perHour)}")
            .appendLine("Nota passageiro: $nota")
            .appendLine("Custo: ${RideEvaluator.brl(a.cost)}")
            .append("LUCRO: ${RideEvaluator.brl(a.profit)}")
        if (a.motivos.isNotEmpty()) sb.append("\n\n⚠ " + a.motivos.joinToString("\n⚠ "))
        detalhes.text = sb.toString()

        panel.visibility = View.VISIBLE
        update()
        handler.removeCallbacks(recolher)
        handler.postDelayed(recolher, 15_000)
    }
}
