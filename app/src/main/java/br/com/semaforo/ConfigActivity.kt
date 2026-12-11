package br.com.semaforo

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** Ajustes do semáforo no próprio celular (usado quando o site não está aberto). */
class ConfigActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var diag: TextView
    private lateinit var custoKm: EditText
    private lateinit var minKm: EditText
    private lateinit var minHora: EditText
    private lateinit var minNota: EditText
    private lateinit var minLucro: EditText
    private lateinit var minValor: EditText
    private lateinit var falar: Switch
    private lateinit var botao: Switch
    private lateinit var preencher: Switch

    private val dp by lazy { resources.displayMetrics.density }
    private fun px(v: Int) = (v * dp).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val c = Config.load(this)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(24), px(20), px(32))
        }

        col.addView(TextView(this).apply {
            text = "🚦 Semáforo de Corridas"
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
        })
        col.addView(TextView(this).apply {
            text = "Lê a corrida que toca na Uber, 99 e inDrive e mostra se vale aceitar.\n\n" +
                if (c.sincronizadoSite) "🔗 Metas e custos sincronizados do RotaLucro. " +
                    "Mudou algo? Altere no RotaLucro (aba Cálculo) que atualiza aqui sozinho."
                else "Abra o RotaLucro e preencha a aba Cálculo para sincronizar as metas."
            setPadding(0, px(4), 0, px(16))
        })

        status = TextView(this).apply {
            textSize = 16f; typeface = Typeface.DEFAULT_BOLD; setTextColor(0xFF000000.toInt())
            setPadding(px(12), px(12), px(12), px(12))
        }
        col.addView(status)

        col.addView(Button(this).apply {
            text = "1. Ativar leitura de tela (Acessibilidade)"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })
        col.addView(TextView(this).apply {
            text = "Procure \"RotaLucro\" em Apps instalados e ative. " +
                "Se aparecer \"Configuração restrita\": Configurações > Apps > RotaLucro > " +
                "⋮ (3 pontinhos) > Permitir configurações restritas, e tente de novo."
            textSize = 13f
            setPadding(0, px(4), 0, px(16))
        })

        col.addView(secao("Seus custos e metas"))
        custoKm = campo(col, "Custo por km rodado (combustível + manutenção) R$", c.custoKm)
        minKm = campo(col, "Mínimo por km (R$/km)", c.minKm)
        minHora = campo(col, "Mínimo por hora (R$/hora)", c.minHora)
        minNota = campo(col, "Nota mínima do passageiro", c.minNota)
        minValor = campo(col, "Valor mínimo da corrida (R$)", c.minValor)
        minLucro = campo(col, "Lucro mínimo da corrida (R$) — 0 = só avisa prejuízo", c.minLucro)

        falar = Switch(this).apply { text = "Falar o resultado em voz alta"; isChecked = c.falar }
        botao = Switch(this).apply { text = "Mostrar botão flutuante"; isChecked = c.mostrarBotao }
        preencher = Switch(this).apply {
            text = "Enviar a corrida lida para o Semáforo do RotaLucro"; isChecked = c.preencherSite
        }
        col.addView(falar); col.addView(botao); col.addView(preencher)

        col.addView(Button(this).apply {
            text = "Salvar"
            setOnClickListener { salvar(); Toast.makeText(context, "Salvo!", Toast.LENGTH_SHORT).show() }
        })

        col.addView(secao("Testar"))
        col.addView(Button(this).apply {
            text = "Simular corrida boa (verde)"
            setOnClickListener { testar(Offer("Teste", 24.90, 9.6, 1.8, 7.8, 22.0, false, 4.95)) }
        })
        col.addView(Button(this).apply {
            text = "Simular corrida ruim (vermelho)"
            setOnClickListener { testar(Offer("Teste", 7.50, 8.2, 2.4, 5.8, 31.0, false, 4.52)) }
        })

        col.addView(secao("Diagnóstico"))
        col.addView(TextView(this).apply {
            text = "Se o botão 🚦 não aparecer ou não ler a corrida, toque em \"Mostrar botão agora\". " +
                "Se não resolver, toque em \"Enviar diagnóstico\" e mande para o suporte."
            textSize = 13f
        })
        col.addView(Button(this).apply {
            text = "Mostrar botão agora"
            setOnClickListener {
                val s = RideAccessibilityService.instance
                val r = s?.mostrarBotao() ?: "Leitura de tela desligada — ative no botão 1"
                Toast.makeText(context, r, Toast.LENGTH_LONG).show()
                atualizarDiag()
            }
        })
        col.addView(Button(this).apply {
            text = "Permitir aparecer sobre outros apps"
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= 23) startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                )
            }
        })
        col.addView(Button(this).apply {
            text = "Enviar diagnóstico (WhatsApp, e-mail…)"
            setOnClickListener {
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Diagnóstico RotaLucro")
                    putExtra(Intent.EXTRA_TEXT, Diag.resumo(this@ConfigActivity))
                }, "Enviar diagnóstico"))
            }
        })
        diag = TextView(this).apply {
            textSize = 12f; setTextIsSelectable(true)
            setPadding(px(10), px(10), px(10), px(10))
            setBackgroundColor(0x22FFFFFF)
        }
        col.addView(diag)

        col.addView(TextView(this).apply {
            text = "Como funciona: R$/km = valor ÷ (km até o passageiro + km da viagem). " +
                "R$/hora = valor ÷ tempo total. Lucro = valor − (km total × custo por km).\n\n" +
                "🟢 ACEITAR: passou em tudo\n🟡 ANALISAR: falhou em 1 critério\n" +
                "🔴 RECUSAR: falhou em 2 ou mais, ou dá prejuízo"
            textSize = 13f
            setPadding(0, px(20), 0, 0)
        })

        setContentView(ScrollView(this).apply { addView(col) })
    }

    override fun onResume() {
        super.onResume()
        val ativo = RideAccessibilityService.instance != null
        status.text = if (ativo) "✅ Semáforo ATIVO" else "❌ Semáforo DESLIGADO — ative a acessibilidade"
        status.setBackgroundColor(if (ativo) 0xFFC8E6C9.toInt() else 0xFFFFCDD2.toInt())
        atualizarDiag()
    }

    private fun atualizarDiag() { diag.text = Diag.resumo(this) }

    private fun secao(t: String) = TextView(this).apply {
        text = t; textSize = 18f; typeface = Typeface.DEFAULT_BOLD
        setPadding(0, px(20), 0, px(8))
    }

    private fun campo(col: LinearLayout, rotulo: String, valor: Double): EditText {
        col.addView(TextView(this).apply { text = rotulo; textSize = 14f })
        return EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(RideEvaluator.fmt(valor).replace(',', '.'))
            gravity = Gravity.START
            col.addView(this)
        }
    }

    private fun EditText.valor(padrao: Double) =
        text.toString().replace(',', '.').toDoubleOrNull() ?: padrao

    private fun salvar() {
        val c = Config.load(this)
        Config(
            custoKm = custoKm.valor(c.custoKm),
            minKm = minKm.valor(c.minKm),
            minHora = minHora.valor(c.minHora),
            minNota = minNota.valor(c.minNota),
            minLucro = minLucro.valor(c.minLucro),
            falar = falar.isChecked,
            mostrarBotao = botao.isChecked,
            minValor = minValor.valor(c.minValor),
            sincronizadoSite = c.sincronizadoSite,
            preencherSite = preencher.isChecked
        ).save(this)
    }

    private fun testar(o: Offer) {
        salvar()
        val s = RideAccessibilityService.instance
        if (s == null) {
            Toast.makeText(this, "Ative a acessibilidade primeiro (botão 1)", Toast.LENGTH_LONG).show()
            return
        }
        s.mostrar(RideEvaluator.evaluate(o, Config.load(this)))
        moveTaskToBack(true)
    }
}
