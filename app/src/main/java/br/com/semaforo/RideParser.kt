package br.com.semaforo

import java.util.Locale

/** Dados de uma oferta de corrida lidos da tela. */
data class Offer(
    val app: String,
    val price: Double,        // valor da corrida (R$)
    val km: Double,           // km total (busca + viagem)
    val kmBusca: Double,      // km até o passageiro
    val kmViagem: Double,     // km da viagem
    val minutes: Double,      // minutos totais (busca + viagem)
    val minutesEstimated: Boolean,
    val rating: Double?       // nota do passageiro (se aparecer)
) {
    fun signature() = String.format(Locale.US, "%s|%.2f|%.1f|%.0f", app, price, km, minutes)
}

/**
 * Lê os textos da tela do app de corrida (Uber, 99, inDrive) e extrai
 * valor, distância, tempo e nota do passageiro.
 */
object RideParser {

    val APPS = mapOf(
        "com.ubercab.driver" to "Uber",
        "com.app99.driver" to "99",
        "sinet.startup.inDriver" to "inDrive"
    )

    /** Descobre o app de corrida pelo pacote (aceita variações de nome). */
    fun appDe(pkg: String?): String? {
        if (pkg == null) return null
        APPS[pkg]?.let { return it }
        val p = pkg.lowercase()
        return when {
            "ubercab" in p && "eats" !in p -> "Uber"
            "app99" in p || "taxis99" in p || "com.didiglobal.driver" in p -> "99"
            "indriver" in p -> "inDrive"
            else -> null
        }
    }

    private val PRICE = Regex("""R\$\s*(\d{1,3}(?:\.\d{3})+,\d{1,2}|\d+(?:[.,]\d{1,2})?)""")
    private val KM = Regex("""(\d+(?:[.,]\d+)?)\s*km\b""", RegexOption.IGNORE_CASE)
    private val METERS = Regex("""(?<![\d.,])(\d{1,4})\s*m\b""")
    private val HOURS = Regex("""(\d+)\s*h(?:oras?)?(?![a-zA-Z/])\s*(?:(\d+)\s*min)?""", RegexOption.IGNORE_CASE)
    private val MINS = Regex("""(\d+)\s*min""", RegexOption.IGNORE_CASE)
    private val RATING_MARK = Regex(
        """(?:★|⭐|nota:?)\s*([1-5][.,]\d{1,2})|([1-5][.,]\d{1,2})\s*(?:★|⭐)""",
        RegexOption.IGNORE_CASE
    )
    private val RATING_ALONE = Regex("""^\s*([1-5][.,]\d{1,2})\s*$""")

    /** Textos que NÃO são a oferta (ganhos do dia, saldo, velocidade...). */
    private val IGNORE = Regex("""hoje|ganhos|saldo|semana|carteira|meta|km/h""", RegexOption.IGNORE_CASE)

    /** Velocidade média usada quando o app não mostra o tempo (km/h). */
    private const val VELOCIDADE_MEDIA = 25.0

    fun parse(nodeTexts: List<String>, app: String): Offer? {
        val texts = nodeTexts.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            .filterNot { IGNORE.containsMatchIn(it) }
        if (texts.isEmpty()) return null

        // 1) Valor da corrida: o maior R$ (inclui bônus/dinâmico já somado)
        val prices = texts.flatMap { t -> PRICE.findAll(t).map { money(it.groupValues[1]) } }
            .filter { it in 3.0..3000.0 }
        val price = prices.maxOrNull() ?: return null

        // Remove o texto dos preços para não confundir com nota/distância
        val clean = texts.map { PRICE.replace(it, " ") }

        // 2) Distância total = busca + viagem
        //    (na tela, a distância até o passageiro vem primeiro)
        val dists = ArrayList<Double>()
        for (t in clean) {
            val achados = KM.findAll(t).map { it.range.first to num(it.groupValues[1]) } +
                METERS.findAll(t).map { it.range.first to num(it.groupValues[1]) / 1000.0 }
            achados.sortedBy { it.first }.forEach { dists += it.second }
        }
        val km = dists.sum()
        if (km !in 0.1..400.0) return null
        val kmBusca = if (dists.size >= 2) dists.first() else 0.0
        val kmViagem = km - kmBusca

        // 3) Tempo total = busca + viagem
        var min = 0.0
        for (t in clean) {
            var rest = t
            HOURS.findAll(t).forEach {
                min += num(it.groupValues[1]) * 60 + (it.groupValues[2].toDoubleOrNull() ?: 0.0)
            }
            rest = HOURS.replace(rest, " ")
            MINS.findAll(rest).forEach { min += num(it.groupValues[1]) }
        }
        val estimated = min <= 0.0 || min > 600
        if (estimated) min = km / VELOCIDADE_MEDIA * 60.0

        // 4) Nota do passageiro
        var rating: Double? = null
        for (t in clean) {
            val m = RATING_MARK.find(t)
            if (m != null) {
                rating = num(m.groupValues[1].ifEmpty { m.groupValues[2] }); break
            }
        }
        if (rating == null) {
            rating = clean.firstNotNullOfOrNull { RATING_ALONE.find(it)?.groupValues?.get(1) }
                ?.let { num(it) }?.takeIf { it != price }
        }

        return Offer(app, price, km, kmBusca, kmViagem, min, estimated, rating)
    }

    private fun num(s: String) = s.replace(',', '.').toDoubleOrNull() ?: 0.0

    private fun money(s: String): Double =
        if (s.contains(',')) s.replace(".", "").replace(',', '.').toDoubleOrNull() ?: 0.0
        else s.toDoubleOrNull() ?: 0.0
}
