package com.wils.jogoaleatorio

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private data class App(val pkg: String, val label: String)

    private val handler = Handler(Looper.getMainLooper())
    private var spinning = false
    private lateinit var icon: ImageView
    private lateinit var title: TextView
    private lateinit var subtitle: TextView
    private lateinit var go: Button

    private val prefs by lazy { getSharedPreferences("jogos", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        refreshSubtitle()
    }

    override fun onResume() {
        super.onResume()
        spinning = false
        go.isEnabled = true
        refreshSubtitle()
    }

    // ---------- Lista de apps ----------

    private fun allLaunchable(): List<App> {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { App(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .filter { it.pkg != packageName }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
    }

    private fun isGame(pkg: String): Boolean {
        return try {
            val info = packageManager.getApplicationInfo(pkg, 0)
            @Suppress("DEPRECATION")
            val oldFlag = (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
            val newCat = android.os.Build.VERSION.SDK_INT >= 26 &&
                info.category == ApplicationInfo.CATEGORY_GAME
            oldFlag || newCat
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    private fun pool(): List<App> {
        val all = allLaunchable()
        val saved = prefs.getStringSet("escolhidos", null)
        return if (saved != null) all.filter { it.pkg in saved } else all.filter { isGame(it.pkg) }
    }

    // ---------- Interface ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
            setBackgroundColor(Color.parseColor("#121212"))
        }

        icon = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(120), dp(120))
            setImageResource(android.R.drawable.ic_menu_help)
            setColorFilter(Color.parseColor("#BB86FC"))
        }

        title = TextView(this).apply {
            text = "O que jogar hoje?"
            setTextColor(Color.WHITE)
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, dp(8))
        }

        subtitle = TextView(this).apply {
            setTextColor(Color.parseColor("#B0B0B0"))
            textSize = 15f
            gravity = Gravity.CENTER
        }

        go = Button(this).apply {
            text = "Surpreende-me"
            setTextColor(Color.BLACK)
            textSize = 18f
            isAllCaps = false
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#BB86FC"))
                cornerRadius = dp(28).toFloat()
            }
            setOnClickListener { sortear() }
        }
        val goParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(56))
        goParams.topMargin = dp(40)

        val pick = Button(this).apply {
            text = "Escolher jogos"
            setTextColor(Color.WHITE)
            isAllCaps = false
            background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                setStroke(dp(1), Color.parseColor("#666666"))
                cornerRadius = dp(28).toFloat()
            }
            setOnClickListener { escolher() }
        }
        val pickParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48))
        pickParams.topMargin = dp(12)

        root.addView(icon)
        root.addView(title)
        root.addView(subtitle)
        root.addView(go, goParams)
        root.addView(pick, pickParams)
        setContentView(root)
    }

    private fun refreshSubtitle() {
        val n = pool().size
        subtitle.text = when (n) {
            0 -> "Nenhum jogo na lista. Toca em \"Escolher jogos\"."
            1 -> "1 jogo na lista"
            else -> "$n jogos na lista"
        }
    }

    // ---------- Sorteio ----------

    private fun sortear() {
        if (spinning) return
        val jogos = pool()
        if (jogos.isEmpty()) {
            Toast.makeText(this, "Escolhe primeiro os teus jogos.", Toast.LENGTH_LONG).show()
            return
        }
        spinning = true
        go.isEnabled = false
        val vencedor = jogos.random()
        val passos = 14
        var i = 0

        val tick = object : Runnable {
            override fun run() {
                val atual = if (i < passos) jogos.random() else vencedor
                mostrar(atual)
                if (i < passos) {
                    i++
                    handler.postDelayed(this, 70L + i * 18L)
                } else {
                    title.setTextColor(Color.parseColor("#BB86FC"))
                    handler.postDelayed({ abrir(vencedor) }, 900)
                }
            }
        }
        title.setTextColor(Color.WHITE)
        handler.post(tick)
    }

    private fun mostrar(app: App) {
        title.text = app.label
        try {
            icon.clearColorFilter()
            icon.setImageDrawable(packageManager.getApplicationIcon(app.pkg))
        } catch (e: PackageManager.NameNotFoundException) {
        }
    }

    private fun abrir(app: App) {
        val launch = packageManager.getLaunchIntentForPackage(app.pkg)
        if (launch == null) {
            Toast.makeText(this, "Não consegui abrir ${app.label}.", Toast.LENGTH_LONG).show()
            spinning = false
            go.isEnabled = true
            return
        }
        startActivity(launch)
    }

    // ---------- Escolher jogos ----------

    private fun escolher() {
        val todas = allLaunchable()
        val atuais = pool().map { it.pkg }.toSet()
        val nomes = todas.map { it.label }.toTypedArray()
        val marcados = BooleanArray(todas.size) { todas[it].pkg in atuais }

        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Marca os teus jogos")
            .setMultiChoiceItems(nomes, marcados) { _, which, checked -> marcados[which] = checked }
            .setPositiveButton("Guardar") { _, _ ->
                val set = todas.filterIndexed { idx, _ -> marcados[idx] }.map { it.pkg }.toSet()
                prefs.edit().putStringSet("escolhidos", set).apply()
                refreshSubtitle()
            }
            .setNeutralButton("Detetar sozinho") { _, _ ->
                prefs.edit().remove("escolhidos").apply()
                refreshSubtitle()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}
