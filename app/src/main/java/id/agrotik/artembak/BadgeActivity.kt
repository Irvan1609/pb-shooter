package id.agrotik.artembak

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Menampilkan QR lencana pemain: ditempel di badan sebagai sasaran tembak. Bisa di-screenshot lalu dicetak. */
class BadgeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { screenBrightness = 1f }
        val id = intent.getIntExtra("id", 1)
        val name = intent.getStringExtra("name") ?: "Pemain"
        val size = minOf(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels) - 40

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.WHITE)
        }
        col.addView(TextView(this).apply {
            text = "#$id  $name"; textSize = 28f; setTextColor(Color.BLACK); gravity = Gravity.CENTER
        })
        col.addView(ImageView(this).apply { setImageBitmap(Qr.bitmap(Qr.badgeText(id), size)) })
        col.addView(TextView(this).apply {
            text = "Screenshot lalu cetak, tempel di dada/punggung.\nBisa juga pakai HP/tablet kedua sebagai lencana."
            textSize = 14f; setTextColor(Color.DKGRAY); gravity = Gravity.CENTER
        })
        setContentView(col)
    }
}
