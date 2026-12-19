package id.agrotik.artembak

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Layar awal: isi nama dan nomor pemain, lihat lencana, mulai main. */
class MainActivity : Activity() {
    private lateinit var nameIn: EditText
    private lateinit var idIn: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getPreferences(MODE_PRIVATE)
        val d = resources.displayMetrics.density
        fun pad(v: Int) = (v * d).toInt()

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad(24), pad(32), pad(24), pad(24))
        }
        fun label(t: String, size: Float = 15f, color: Int = Color.LTGRAY) = TextView(this).apply {
            text = t; textSize = size; setTextColor(color); setPadding(0, pad(10), 0, pad(4))
        }
        col.addView(label("AR TEMBAK", 30f, Color.rgb(255, 61, 61)).apply { gravity = Gravity.CENTER })
        col.addView(label("Tembak-tembakan dunia nyata lewat kamera + WiFi", 14f).apply { gravity = Gravity.CENTER })

        col.addView(label("Nama"))
        nameIn = EditText(this).apply {
            setText(prefs.getString("name", "")); hint = "mis. Irvan"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        col.addView(nameIn)
        col.addView(label("Nomor pemain (1–99, harus beda tiap orang)"))
        idIn = EditText(this).apply {
            setText(prefs.getInt("id", (1..99).random()).toString()); setTextColor(Color.WHITE)
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        col.addView(idIn)

        fun button(t: String, bg: Int, click: () -> Unit) = Button(this).apply {
            text = t; setTextColor(Color.WHITE); setBackgroundColor(bg); textSize = 17f
            layoutParams = LinearLayout.LayoutParams(-1, pad(56)).apply { topMargin = pad(14) }
            setOnClickListener { click() }
        }
        col.addView(button("LENCANA SAYA (QR)", Color.rgb(50, 55, 70)) { open(BadgeActivity::class.java) })
        col.addView(button("MULAI MAIN", Color.rgb(200, 40, 40)) { open(GameActivity::class.java) })

        col.addView(label(
            "Cara main:\n" +
                "1. Semua HP tersambung ke WiFi/hotspot yang sama (tanpa internet pun bisa).\n" +
                "2. Tiap pemain buka \"Lencana saya\", cetak/tampilkan QR-nya dan tempel di dada atau punggung (±10 cm).\n" +
                "3. Tekan Mulai main. Arahkan bidikan ke lencana lawan: bidikan jadi merah = terkunci.\n" +
                "4. Ketuk layar atau tombol volume bawah untuk menembak; volume atas = isi ulang.\n" +
                "5. 4 tembakan = tumbang, hidup lagi setelah 8 detik. Skor tampil di kanan atas.",
            14f,
        ))
        setContentView(ScrollView(this).apply { addView(col) })
    }

    private fun open(cls: Class<*>) {
        val name = nameIn.text.toString().trim().take(14)
        val id = idIn.text.toString().toIntOrNull()
        if (name.isEmpty()) { toast("Isi nama dulu"); return }
        if (id == null || id !in 1..99) { toast("Nomor pemain harus 1–99"); return }
        getPreferences(MODE_PRIVATE).edit().putString("name", name).putInt("id", id).apply()
        startActivity(Intent(this, cls).putExtra("id", id).putExtra("name", name))
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
}
