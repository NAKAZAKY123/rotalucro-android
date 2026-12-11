package br.com.semaforo

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors

class SupabaseConfigActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var url: EditText
    private lateinit var anon: EditText
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val (savedUrl, savedAnon) = SupabaseRepository.config(this)
        val dp = resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(24), px(20), px(28))
            setBackgroundColor(Color.rgb(10, 12, 15))
        }
        col.addView(TextView(this).apply {
            text = "Conectar Supabase"
            textSize = 24f
            setTextColor(Color.WHITE)
        })
        col.addView(TextView(this).apply {
            text = "Informe a Project URL e a chave anon/public do seu projeto Supabase. Nunca use a service_role key no aplicativo."
            textSize = 14f
            setTextColor(0xFFB0BEC5.toInt())
            setPadding(0, px(10), 0, px(16))
        })
        url = EditText(this).apply {
            hint = "https://seu-projeto.supabase.co"
            setText(savedUrl)
            setTextColor(Color.WHITE)
            setHintTextColor(0xFF9AA4B2.toInt())
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }
        anon = EditText(this).apply {
            hint = "Chave anon/public"
            setText(savedAnon)
            setTextColor(Color.WHITE)
            setHintTextColor(0xFF9AA4B2.toInt())
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        col.addView(url)
        col.addView(anon)
        status = TextView(this).apply {
            text = "Aguardando configuração."
            textSize = 13f
            setTextColor(0xFFB0BEC5.toInt())
            setPadding(0, px(12), 0, px(12))
        }
        col.addView(status)
        col.addView(Button(this).apply {
            text = "Salvar e testar conexão"
            isAllCaps = false
            setOnClickListener {
                val u = url.text.toString().trim()
                val k = anon.text.toString().trim()
                if (!u.startsWith("https://") || k.isBlank()) {
                    status.text = "Preencha a URL https:// e a chave anon/public."
                    return@setOnClickListener
                }
                SupabaseRepository.saveConfig(this@SupabaseConfigActivity, u, k)
                status.text = "Conectando..."
                isEnabled = false
                executor.execute {
                    try {
                        val message = SupabaseRepository.testConnection(this@SupabaseConfigActivity)
                        runOnUiThread { status.text = "✓ $message"; isEnabled = true }
                    } catch (e: Exception) {
                        runOnUiThread { status.text = "Falha: ${e.message}"; isEnabled = true }
                    }
                }
            }
        })
        col.addView(Button(this).apply {
            text = "Voltar ao RotaLucro"
            isAllCaps = false
            setOnClickListener { finish() }
        })
        setContentView(ScrollView(this).apply { addView(col) })
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}
