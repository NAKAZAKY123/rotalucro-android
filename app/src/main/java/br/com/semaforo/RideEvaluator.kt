package br.com.semaforo

import android.content.Context
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

enum class Sinal(val cor: Int, val titulo: String, val fala: String) {
    VERDE(0xFF2E7D32.toInt(), "ACEITAR", "Aceitar"),
    AMARELO(0xFFF9A825.toInt(), "ANALISAR", "Atenção"),
    VERMELHO(0xFFC62828.toInt(), "RECUSAR", "Recusar")
}

data class Analysis(
    val offer: Offer,
    val perKm: Double,
    val perHour: Double,
    val cost: Double,
    val profit: Double,
    val sinal: Sinal,
    val motivos: List<String>
)

/** Configurações do motorista (salvas no celular). */
data class Config(
    val custoKm: Double,    // gasto por km rodado (combustível + manutenção)
    val minKm: Double,      // R$/km mínimo aceitável
    val minHora: Double,    // R$/hora mínimo aceitável
    val minNota: Double,    // nota mínima do passageiro
    val minLucro: Double,   // lucro mínimo da corrida (R$)
    val falar: Boolean,
    val mostrarBotao: Boolean,
    val minValor: Double = 0.0,           // valor mínimo da corrida (R$)
    val sincronizadoSite: Boolean = false, // metas vieram do RotaLucro
    val preencherSite: Boolean = true      // jogar a corrida no Semáforo do site
) {
    fun save(c: Context) {
        prefs(c).edit()
            .putFloat("minValor", minValor.toFloat())
            .putBoolean("sincronizadoSite", sincronizadoSite)
            .putBoolean("preencherSite", preencherSite)
            .putFloat("custoKm", custoKm.toFloat())
            .putFloat("minKm", minKm.toFloat())
            .putFloat("minHora", minHora.toFloat())
            .putFloat("minNota", minNota.toFloat())
            .putFloat("minLucro", minLucro.toFloat())
            .putBoolean("falar", falar)
            .putBoolean("mostrarBotao", mostrarBotao)
            .apply()
    }

    companion object {
        fun prefs(c: Context) = c.getSharedPreferences("semaforo", Context.MODE_PRIVATE)

        fun load(c: Context): Config {
            val p = prefs(c)
            return Config(
                custoKm = p.getFloat("custoKm", 0.45f).toDouble(),
                minKm = p.getFloat("minKm", 1.80f).toDouble(),
                minHora = p.getFloat("minHora", 40f).toDouble(),
                minNota = p.getFloat("minNota", 4.70f).toDouble(),
                minLucro = p.getFloat("minLucro", 0f).toDouble(),
                falar = p.getBoolean("falar", true),
                mostrarBotao = p.getBoolean("mostrarBotao", true),
                minValor = p.getFloat("minValor", 0f).toDouble(),
                sincronizadoSite = p.getBoolean("sincronizadoSite", false),
                preencherSite = p.getBoolean("preencherSite", true)
            )
        }
    }
}

object RideEvaluator {

    fun evaluate(o: Offer, c: Config): Analysis {
        val perKm = o.price / o.km
        val perHour = o.price / (o.minutes / 60.0)
        val cost = o.km * c.custoKm
        val profit = o.price - cost

        val motivos = mutableListOf<String>()
        if (c.minValor > 0 && o.price < c.minValor) motivos += "Valor abaixo de ${brl(c.minValor)}"
        if (perKm < c.minKm) motivos += "R$/km abaixo de ${brl(c.minKm)}"
        if (perHour < c.minHora) motivos += "R$/hora abaixo de ${brl(c.minHora)}"
        if (o.rating != null && o.rating < c.minNota) motivos += "Nota abaixo de ${fmt(c.minNota)}"
        if (c.minLucro > 0 && profit < c.minLucro) motivos += "Lucro abaixo de ${brl(c.minLucro)}"

        val sinal = when {
            profit <= 0 || motivos.size >= 2 -> Sinal.VERMELHO
            motivos.size == 1 -> Sinal.AMARELO
            else -> Sinal.VERDE
        }
        return Analysis(o, perKm, perHour, cost, profit, sinal, motivos)
    }

    /** Frase falada pelo celular. */
    fun speech(a: Analysis): String =
        "${a.sinal.fala}. ${falaReais(a.perKm)} por quilômetro, " +
            "${falaReais(a.perHour)} por hora, lucro de ${falaReais(a.profit)} reais."

    private fun falaReais(v: Double): String {
        val neg = v < 0
        val abs = kotlin.math.abs(v)
        val r = floor(abs).toInt()
        val cent = ((abs - r) * 100).roundToInt().coerceAtMost(99)
        val s = if (cent == 0) "$r" else "$r e $cent"
        return if (neg) "menos $s" else s
    }

    private val BR = Locale.forLanguageTag("pt-BR")
    fun brl(v: Double) = "R$ " + String.format(BR, "%.2f", v)
    fun fmt(v: Double) = String.format(BR, "%.2f", v)
}
