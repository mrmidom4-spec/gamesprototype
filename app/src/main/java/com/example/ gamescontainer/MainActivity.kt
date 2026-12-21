package com.example.gamescontainer

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

class MainActivity : ComponentActivity() {

    private lateinit var repo: GameRepository
    private lateinit var listLayout: LinearLayout

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        Toast.makeText(this, "جارٍ التثبيت...", Toast.LENGTH_SHORT).show()
        Thread {
            val result = repo.install(uri)
            runOnUiThread {
                result
                    .onSuccess { Toast.makeText(this, "تمت إضافة: ${it.name}", Toast.LENGTH_SHORT).show() }
                    .onFailure { Toast.makeText(this, "فشل التثبيت: ${it.message}", Toast.LENGTH_LONG).show() }
                refresh()
            }
        }.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repo = GameRepository(this)

        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        root.addView(TextView(this).apply {
            text = "منصة الألعاب — نموذج تجريبي"
            textSize = 22f
        })
        root.addView(Button(this).apply {
            text = "＋ إضافة لعبة"
            setOnClickListener {
                picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
            }
        })
        listLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { addView(listLayout) })
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        listLayout.removeAllViews()
        val games = repo.list()
        if (games.isEmpty()) {
            listLayout.addView(TextView(this).apply {
                text = "لا توجد ألعاب بعد. اضغط «إضافة لعبة» واختر ملف zip."
                setPadding(0, 32, 0, 0)
            })
            return
        }
        for (g in games) {
            listLayout.addView(Button(this).apply {
                text = "${g.name}   •   ${g.engine}"
                setOnClickListener { chooseMode(g) }
                setOnLongClickListener { confirmDelete(g); true }
            })
        }
    }

    private fun chooseMode(g: GameInfo) {
        val labels = mapOf(
            "pass_and_play" to "مرر والعب",
            "vs_computer" to "ضد الحاسوب"
        )
        val available = g.modes.filter { it in labels }
        if (available.isEmpty()) {
            Toast.makeText(this, "اللعبة لا تدعم أي وضع متاح حاليًا", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(g.name)
            .setItems(available.map { labels[it]!! }.toTypedArray()) { _, i ->
                startActivity(
                    Intent(this, GameActivity::class.java)
                        .putExtra("id", g.id)
                        .putExtra("mode", available[i])
                )
            }
            .show()
    }

    private fun confirmDelete(g: GameInfo) {
        AlertDialog.Builder(this)
            .setTitle("حذف ${g.name}؟")
            .setPositiveButton("حذف") { _, _ ->
                repo.delete(g.id)
                refresh()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }
}
