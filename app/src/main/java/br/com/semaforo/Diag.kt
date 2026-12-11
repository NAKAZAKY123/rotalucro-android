package br.com.semaforo

import android.content.Context
import android.os.Build
import android.provider.Settings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Diagnóstico: guarda o que o semáforo fez por último,
 * para o motorista ver (e mandar) quando algo não funciona.
 */
object Diag {
    private fun p(c: Context) = c.getSharedPreferences("diag", Context.MODE_PRIVATE)
    private val HORA = SimpleDateFormat("dd/MM HH:mm:ss", Locale.forLanguageTag("pt-BR"))
    private fun agora() = HORA.format(Date())

    fun conectou(c: Context) = p(c).edit().putString("conectou", agora()).apply()
    fun botao(c: Context, s: String) = p(c).edit().putString("botao", "$s (${agora()})").apply()
    fun evento(c: Context, pkg: String) =
        p(c).edit().putString("evento", "$pkg (${agora()})").apply()

    fun leitura(c: Context, pkg: String, textos: List<String>, resultado: String) {
        val amostra = textos.take(80).joinToString(" | ").take(3000)
        p(c).edit()
            .putString("leitura", "$pkg (${agora()}) — ${textos.size} textos")
            .putString("resultado", resultado)
            .putString("textos", amostra)
            .apply()
    }

    fun resumo(c: Context): String {
        val d = p(c)
        val versao = try {
            c.packageManager.getPackageInfo(c.packageName, 0).versionName
        } catch (_: Exception) { "?" }
        val sobrepor = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c)
        return buildString {
            appendLine("RotaLucro $versao • Android ${Build.VERSION.RELEASE} • ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Leitura de tela ligada agora: " + if (RideAccessibilityService.instance != null) "SIM" else "NÃO")
            appendLine("Última vez que ligou: " + (d.getString("conectou", null) ?: "nunca"))
            appendLine("Botão flutuante: " + (d.getString("botao", null) ?: "ainda não tentou"))
            appendLine("Permissão aparecer sobre apps: " + if (sobrepor) "sim" else "não")
            appendLine("Último evento de app de corrida: " + (d.getString("evento", null) ?: "nenhum"))
            appendLine("Última leitura: " + (d.getString("leitura", null) ?: "nenhuma"))
            appendLine("Resultado: " + (d.getString("resultado", null) ?: "—"))
            append("Textos lidos: " + (d.getString("textos", null) ?: "—"))
        }
    }
}
