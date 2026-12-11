package br.com.semaforo

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.Executors
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Interface 100% nativa Android. Os dados financeiros ficam locais nesta primeira etapa;
 * a sincronização Supabase será conectada na próxima etapa.
 */
class NativeDashboard(private val activity: MainActivity) : LinearLayout(activity) {
    private val prefs = activity.getSharedPreferences("rotalucro_native", Context.MODE_PRIVATE)
    private val money = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))
    private val content = LinearLayout(activity)
    private val balanceText = TextView(activity)
    private val incomeText = TextView(activity)
    private val expenseText = TextView(activity)
    private val rideText = TextView(activity)
    private val calculatorResult = TextView(activity)
    private val lastRideText = TextView(activity)
    private var currentPage = "inicio"
    private val executor = Executors.newSingleThreadExecutor()

    init {
        orientation = VERTICAL
        setBackgroundColor(Color.rgb(10, 12, 15))
        val header = LinearLayout(activity).apply {
            orientation = VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(14))
        }
        header.addView(label("ROTALUCRO", 23, Color.WHITE, true))
        header.addView(label("CONTROLE INTELIGENTE DE GANHOS", 10, MUTED, true))
        val status = label("●  PAINEL NATIVO ANDROID", 11, RED, true)
        status.setPadding(0, dp(12), 0, 0)
        header.addView(status)
        addView(header)

        val nav = LinearLayout(activity).apply {
            orientation = HORIZONTAL
            setPadding(dp(12), dp(4), dp(12), dp(10))
        }
        nav.addView(navButton("Visão geral") { showPage("inicio") }, LinearLayout.LayoutParams(0, dp(44), 1f))
        nav.addView(navButton("Calculadora") { showPage("calculadora") }, LinearLayout.LayoutParams(0, dp(44), 1f))
        nav.addView(navButton("Histórico") { showPage("historico") }, LinearLayout.LayoutParams(0, dp(44), 1f))
        nav.addView(navButton("Ofertas") { showPage("ofertas") }, LinearLayout.LayoutParams(0, dp(44), 1f))
        nav.addView(navButton("Semáforo") { activity.startActivity(android.content.Intent(activity, ConfigActivity::class.java)) }, LinearLayout.LayoutParams(0, dp(44), 1f))
        addView(nav)

        val scroller = ScrollView(activity)
        content.orientation = VERTICAL
        content.setPadding(dp(16), dp(4), dp(16), dp(28))
        scroller.addView(content)
        addView(scroller, LayoutParams(-1, 0, 1f))
        showPage("inicio")
        carregarSupabase()
    }

    fun atualizarCorrida(a: Analysis) {
        lastRideText.text = "Última oferta: ${money.format(a.offer.price)} • ${fmt(a.offer.km)} km • ${a.offer.minutes.toInt()} min\n${a.sinal.titulo}  |  ${money.format(a.perKm)}/km  |  lucro estimado ${money.format(a.profit)}"
    }

    private fun showPage(page: String) {
        currentPage = page
        content.removeAllViews()
        when (page) {
            "inicio" -> showHome()
            "calculadora" -> showCalculator()
            "historico" -> showHistory()
            "ofertas" -> showOfferHistory()
            else -> showHome()
        }
    }

    private fun showHome() {
        val weekKey = LocalDate.now().with(java.time.DayOfWeek.MONDAY).toString()
        val income = prefs.getFloat("income_$weekKey", 0f).toDouble()
        val expense = prefs.getFloat("expense_$weekKey", 0f).toDouble()
        val goal = prefs.getFloat("goal", 2700f).toDouble()
        val balance = income - expense
        content.addView(label("Seu painel", 22, Color.WHITE, true))
        content.addView(label("Acompanhe o dinheiro que entra e sai.", 13, MUTED, false))
        content.addView(space(14))
        val hero = card()
        hero.addView(label("SALDO REGISTRADO", 11, MUTED, true))
        balanceText.text = money.format(balance)
        balanceText.textSize = 30f
        balanceText.setTextColor(if (balance >= 0) GREEN else RED)
        balanceText.typeface = Typeface.DEFAULT_BOLD
        hero.addView(balanceText)
        hero.addView(label("Meta semanal: ${money.format(goal)}", 13, Color.WHITE, false))
        val progress = if (goal > 0) (income / goal * 100).toInt().coerceIn(0, 100) else 0
        hero.addView(label("$progress% da meta de ganhos registrada", 11, MUTED, false))
        content.addView(hero)
        val row = LinearLayout(activity).apply { orientation = HORIZONTAL }
        row.addView(metricCard("GANHOS", income, GREEN), LinearLayout.LayoutParams(0, dp(100), 1f))
        row.addView(metricCard("DESPESAS", expense, RED), LinearLayout.LayoutParams(0, dp(100), 1f))
        content.addView(row)
        content.addView(space(16))
        content.addView(label("Lançamento rápido", 18, Color.WHITE, true))
        val amount = edit("Valor em reais", true)
        val description = edit("Descrição (ex.: corrida Uber, recarga)", false)
        val type = LinearLayout(activity).apply { orientation = HORIZONTAL }
        val gain = navButton("Adicionar ganho") { saveEntry(amount, description, true) }
        val cost = navButton("Adicionar despesa") { saveEntry(amount, description, false) }
        type.addView(gain, LinearLayout.LayoutParams(0, dp(48), 1f))
        type.addView(cost, LinearLayout.LayoutParams(0, dp(48), 1f))
        content.addView(amount)
        content.addView(space(8))
        content.addView(description)
        content.addView(space(8))
        content.addView(type)
        content.addView(space(18))
        content.addView(label("Copiloto de corridas", 18, Color.WHITE, true))
        lastRideText.text = "Aguardando uma oferta detectada pelo Semáforo."
        lastRideText.setTextColor(MUTED)
        lastRideText.textSize = 13f
        content.addView(panel(lastRideText))
        content.addView(space(10))
        content.addView(navButton("Abrir configurações do Semáforo") {
            activity.startActivity(android.content.Intent(activity, ConfigActivity::class.java))
        })
    }

    fun atualizarDados() { carregarSupabase() }

    private fun carregarSupabase() {
        if (!SupabaseRepository.configured(activity)) return
        executor.execute {
            try {
                val monday = LocalDate.now().with(java.time.DayOfWeek.MONDAY)
                val start = monday.atStartOfDay(ZoneId.systemDefault()).toInstant().toString()
                val entries = SupabaseRepository.listEntries(activity, start)
                var gains = 0.0
                var expenses = 0.0
                for (i in 0 until entries.length()) {
                    val item = entries.getJSONObject(i)
                    if (item.optString("type") == "income") gains += item.optDouble("amount")
                    else expenses += item.optDouble("amount")
                }
                val weekKey = monday.toString()
                prefs.edit().putFloat("income_$weekKey", gains.toFloat())
                    .putFloat("expense_$weekKey", expenses.toFloat()).apply()
                activity.runOnUiThread { if (currentPage == "inicio") showPage("inicio") }
            } catch (_: Exception) { }
        }
    }


    private fun showHistory() {
        content.addView(label("Histórico de lançamentos", 22, Color.WHITE, true))
        content.addView(label("Entradas e despesas registradas na sua conta.", 13, MUTED, false))
        content.addView(space(10))
        content.addView(navButton("ATUALIZAR HISTÓRICO") { loadHistory() })
        content.addView(space(10))
        val status = label("Buscando lançamentos...", 13, MUTED, false).apply { tag = "history_status" }
        content.addView(status)
        loadHistory(status)
    }

    private fun loadHistory(statusView: TextView? = null) {
        val status = statusView ?: content.findViewWithTag<TextView>("history_status")
        val target = status ?: label("Atualizando...", 13, MUTED, false).also {
            it.tag = "history_status"
            content.addView(it)
        }
        if (!SupabaseRepository.configured(activity)) {
            target.text = "Conecte o Supabase para consultar o histórico sincronizado. Os totais locais continuam disponíveis no painel."
            return
        }
        target.text = "Carregando lançamentos..."
        executor.execute {
            try {
                val since = LocalDate.now().minusDays(30)
                    .atStartOfDay(ZoneId.systemDefault()).toInstant().toString()
                val entries = SupabaseRepository.listEntries(activity, since)
                activity.runOnUiThread {
                    if (currentPage != "historico") return@runOnUiThread
                    content.removeViews(content.indexOfChild(target) + 1,
                        (content.childCount - content.indexOfChild(target) - 1).coerceAtLeast(0))
                    if (entries.length() == 0) {
                        target.text = "Nenhum lançamento encontrado nos últimos 30 dias."
                        return@runOnUiThread
                    }
                    target.text = "${entries.length()} lançamento(s) nos últimos 30 dias"
                    for (i in 0 until entries.length()) {
                        val item = entries.getJSONObject(i)
                        val income = item.optString("type") == "income"
                        val category = item.optString("category", "Outros")
                        val note = item.optString("note")
                        val amount = item.optDouble("amount")
                        val dateRaw = item.optString("occurred_at")
                        val date = try {
                            java.time.OffsetDateTime.parse(dateRaw)
                                .atZoneSameInstant(ZoneId.systemDefault())
                                .format(DateTimeFormatter.ofPattern("dd/MM/yyyy • HH:mm"))
                        } catch (_: Exception) { dateRaw }
                        val entryCard = card()
                        val line = LinearLayout(activity).apply {
                            orientation = HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                        }
                        val details = LinearLayout(activity).apply {
                            orientation = VERTICAL
                        }
                        details.addView(label(category, 15, Color.WHITE, true))
                        if (note.isNotBlank() && note != category) {
                            details.addView(label(note, 12, MUTED, false))
                        }
                        details.addView(label(date, 10, MUTED, false))
                        line.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
                        val value = label((if (income) "+" else "−") + money.format(amount),
                            14, if (income) GREEN else RED, true)
                        value.gravity = Gravity.END or Gravity.CENTER_VERTICAL
                        line.addView(value)
                        entryCard.addView(line)
                        content.addView(entryCard)
                    }
                }
            } catch (e: Exception) {
                activity.runOnUiThread {
                    target.text = "Não foi possível carregar o histórico: ${e.message}"
                }
            }
        }
    }


    private fun showOfferHistory() {
        content.addView(label("Ofertas analisadas", 22, Color.WHITE, true))
        content.addView(label("Registro local das ofertas que o copiloto identificou. Uma oferta não significa corrida aceita ou ganho recebido.", 13, MUTED, false))
        content.addView(space(10))
        val offers = RideOfferStore.list(activity)
        content.addView(label("${offers.length()} oferta(s) guardadas neste aparelho", 12, RED, true))
        content.addView(space(8))
        if (offers.length() == 0) {
            content.addView(panel(label("Quando o Semáforo identificar uma oferta do Uber, 99 ou inDrive, ela aparecerá aqui.", 13, MUTED, false)))
            return
        }
        for (i in 0 until offers.length()) {
            val item = offers.getJSONObject(i)
            val card = card()
            val app = item.optString("app", "App")
            val value = item.optDouble("valor")
            val km = item.optDouble("km")
            val minutes = item.optDouble("minutos")
            val perKm = item.optDouble("porKm")
            val perHour = item.optDouble("porHora")
            val profit = item.optDouble("lucro")
            val signal = item.optString("sinal", "amarelo").uppercase(Locale.ROOT)
            val time = try {
                java.time.Instant.ofEpochMilli(item.optLong("quando"))
                    .atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
            } catch (_: Exception) { "Data indisponível" }
            card.addView(label("$app • $time", 12, MUTED, true))
            card.addView(label("${money.format(value)} • ${fmt(km)} km • ${minutes.toInt()} min", 16, Color.WHITE, true))
            card.addView(label("$signal  |  ${money.format(perKm)}/km  |  ${money.format(perHour)}/h", 12, RED, true))
            card.addView(label("Lucro estimado: ${money.format(profit)}", 13, if (profit >= 0) GREEN else RED, true))
            val reasons = item.optJSONArray("motivos")
            if (reasons != null && reasons.length() > 0) {
                val why = (0 until reasons.length()).joinToString(" • ") { reasons.optString(it) }
                card.addView(label(why, 11, MUTED, false))
            }
            content.addView(card)
        }
        content.addView(navButton("LIMPAR HISTÓRICO DE OFERTAS") {
            RideOfferStore.clear(activity)
            showPage("ofertas")
        })
    }

    private fun showCalculator() {
        content.addView(label("Calculadora de corrida", 22, Color.WHITE, true))
        content.addView(label("Veja quanto sobra depois do custo estimado por quilômetro.", 13, MUTED, false))
        content.addView(space(14))
        val price = edit("Valor oferecido (R$)", true)
        val km = edit("Distância total (km)", true)
        val minutes = edit("Tempo estimado (minutos)", true)
        val costKm = edit("Seu custo por km (R$)", true)
        costKm.setText(Config.load(activity).custoKm.toString())
        content.addView(price); content.addView(space(8))
        content.addView(km); content.addView(space(8))
        content.addView(minutes); content.addView(space(8))
        content.addView(costKm); content.addView(space(12))
        calculatorResult.text = "Preencha os dados e toque em calcular."
        calculatorResult.setTextColor(Color.WHITE)
        calculatorResult.textSize = 15f
        content.addView(panel(calculatorResult))
        content.addView(space(10))
        content.addView(navButton("CALCULAR LUCRO DA CORRIDA") {
            val v = price.number(); val d = km.number(); val t = minutes.number(); val c = costKm.number()
            if (v <= 0 || d <= 0 || t <= 0 || c < 0) {
                calculatorResult.text = "Confira os valores. Valor, distância e tempo precisam ser maiores que zero."
            } else {
                val cost = d * c
                val profit = v - cost
                calculatorResult.text = "VALOR POR KM: ${money.format(v / d)}\nVALOR POR HORA: ${money.format(v / (t / 60.0))}\nCUSTO ESTIMADO: ${money.format(cost)}\nLUCRO ESTIMADO: ${money.format(profit)}"
                calculatorResult.setTextColor(if (profit >= 0) GREEN else RED)
            }
        })
    }

    private fun saveEntry(amount: EditText, description: EditText, isIncome: Boolean) {
        val value = amount.number()
        if (value <= 0) { amount.error = "Informe um valor maior que zero"; return }
        val monday = LocalDate.now().with(java.time.DayOfWeek.MONDAY)
        val weekKey = monday.toString()
        val key = if (isIncome) "income_$weekKey" else "expense_$weekKey"
        if (SupabaseRepository.configured(activity)) {
            amount.isEnabled = false
            executor.execute {
                try {
                    val category = when {
                        description.text.toString().contains("uber", true) -> "Uber"
                        description.text.toString().contains("99") -> "99"
                        description.text.toString().contains("recarga", true) -> "Recarga"
                        description.text.toString().contains("combust", true) -> "Combustível"
                        description.text.toString().contains("manuten", true) -> "Manutenção"
                        description.text.toString().contains("alimenta", true) -> "Alimentação"
                        else -> "Outros"
                    }
                    SupabaseRepository.insertEntry(activity, if (isIncome) "income" else "expense",
                        category, value, description.text.toString().trim())
                    carregarSupabase()
                    activity.runOnUiThread {
                        amount.isEnabled = true
                        amount.text.clear()
                        description.text.clear()
                    }
                } catch (e: Exception) {
                    activity.runOnUiThread {
                        amount.isEnabled = true
                        amount.error = "Falha ao sincronizar: ${e.message}"
                    }
                }
            }
        } else {
            val total = prefs.getFloat(key, 0f) + value.toFloat()
            prefs.edit().putFloat(key, total).apply()
            amount.text.clear()
            description.text.clear()
            showPage("inicio")
        }
    }

    private fun metricCard(title: String, value: Double, color: Int): View {
        val box = card()
        box.addView(label(title, 10, MUTED, true))
        val v = label(money.format(value), 17, color, true)
        box.addView(v)
        return box
    }

    private fun card(): LinearLayout = LinearLayout(activity).apply {
        orientation = VERTICAL
        setPadding(dp(15), dp(14), dp(15), dp(14))
        background = shape(Color.rgb(23, 27, 33), 16)
        val p = LayoutParams(-1, LayoutParams.WRAP_CONTENT)
        p.bottomMargin = dp(10)
        layoutParams = p
    }

    private fun panel(view: View): LinearLayout = card().apply { addView(view) }

    private fun label(text: String, size: Int, color: Int, bold: Boolean): TextView =
        TextView(activity).apply {
            this.text = text
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(3), 0, dp(3))
        }

    private fun edit(hintText: String, decimal: Boolean): EditText = EditText(activity).apply {
        hint = hintText
        setTextColor(Color.WHITE)
        setHintTextColor(MUTED)
        textSize = 15f
        inputType = if (decimal) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL else InputType.TYPE_CLASS_TEXT
        setPadding(dp(13), dp(9), dp(13), dp(9))
        background = shape(Color.rgb(28, 33, 40), 12)
    }

    private fun navButton(text: String, action: () -> Unit): Button = Button(activity).apply {
        this.text = text
        textSize = 11f
        isAllCaps = false
        setTextColor(Color.WHITE)
        background = shape(RED, 12)
        setOnClickListener { action() }
    }

    private fun shape(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun space(height: Int) = View(activity).apply { layoutParams = LayoutParams(1, dp(height)) }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun EditText.number(): Double = text.toString().trim().replace(",", ".").toDoubleOrNull() ?: 0.0
    private fun fmt(v: Double) = String.format(Locale("pt", "BR"), "%.1f", v)

    companion object {
        private const val RED = 0xFFE53935.toInt()
        private const val GREEN = 0xFF4CAF50.toInt()
        private const val MUTED = 0xFF9AA4B2.toInt()
    }
}
