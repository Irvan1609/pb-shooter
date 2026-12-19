package id.agrotik.artembak

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View

/** Lapisan AR di atas kamera: bidikan, nyawa, peluru, papan skor, dan kabar tembakan. */
class HudView(context: Context) : View(context) {
    var state: GameState? = null
    var lockedId: Int? = null
    var aimFraction = 0.45f
    var status: String = ""

    private val dp = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setShadowLayer(4f, 0f, 0f, Color.BLACK)
    }

    override fun onDraw(c: Canvas) {
        val s = state ?: return
        val now = System.currentTimeMillis()
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2
        val cy = h / 2

        // Kilat merah saat tertembak.
        val sinceHit = now - s.lastHitTakenAt
        if (sinceHit < 400) {
            p.style = Paint.Style.FILL
            p.color = Color.argb((140 * (1 - sinceHit / 400f)).toInt(), 255, 0, 0)
            c.drawRect(0f, 0f, w, h, p)
        }

        // Area bidikan (kotak deteksi) dan crosshair.
        val locked = lockedId != null && lockedId != s.me.id
        val col = if (locked) Color.rgb(255, 61, 61) else Color.WHITE
        val half = minOf(w, h) * aimFraction / 2
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2 * dp
        p.color = Color.argb(110, Color.red(col), Color.green(col), Color.blue(col))
        val L = half * 0.25f
        for ((sx, sy) in listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1)) {
            val x = cx + sx * half
            val y = cy + sy * half
            c.drawLine(x, y, x - sx * L, y, p)
            c.drawLine(x, y, x, y - sy * L, p)
        }
        p.color = col
        p.strokeWidth = 3 * dp
        val r = 22 * dp
        c.drawCircle(cx, cy, r, p)
        c.drawLine(cx - r * 1.8f, cy, cx - r * 0.5f, cy, p)
        c.drawLine(cx + r * 0.5f, cy, cx + r * 1.8f, cy, p)
        c.drawLine(cx, cy - r * 1.8f, cx, cy - r * 0.5f, p)
        c.drawLine(cx, cy + r * 0.5f, cx, cy + r * 1.8f, p)
        if (now - s.lastHitGivenAt < 250) {
            p.color = Color.YELLOW
            val k = r * 0.9f
            c.drawLine(cx - k, cy - k, cx - k / 2, cy - k / 2, p)
            c.drawLine(cx + k, cy - k, cx + k / 2, cy - k / 2, p)
            c.drawLine(cx - k, cy + k, cx - k / 2, cy + k / 2, p)
            c.drawLine(cx + k, cy + k, cx + k / 2, cy + k / 2, p)
        }
        if (locked) {
            text.textSize = 16 * dp
            text.color = col
            text.textAlign = Paint.Align.CENTER
            c.drawText("${s.nameOf(lockedId!!)}  ${s.others[lockedId!!]?.hp ?: "?"} HP", cx, cy - r * 2.4f, text)
        }

        // Nyawa (kiri bawah).
        val pad = 16 * dp
        val barW = 200 * dp
        val barH = 14 * dp
        val by = h - pad - barH
        p.style = Paint.Style.FILL
        p.color = Color.argb(150, 0, 0, 0)
        c.drawRoundRect(RectF(pad, by, pad + barW, by + barH), barH / 2, barH / 2, p)
        val frac = s.me.hp / Rules.MAX_HP.toFloat()
        p.color = if (frac > 0.5f) Color.rgb(60, 220, 120) else if (frac > 0.25f) Color.rgb(255, 190, 40) else Color.rgb(255, 61, 61)
        if (frac > 0) c.drawRoundRect(RectF(pad, by, pad + barW * frac, by + barH), barH / 2, barH / 2, p)
        text.color = Color.WHITE
        text.textAlign = Paint.Align.LEFT
        text.textSize = 15 * dp
        c.drawText("${s.me.name}  ${s.me.hp} HP", pad, by - 8 * dp, text)

        // Peluru (kanan bawah).
        text.textAlign = Paint.Align.RIGHT
        text.textSize = 30 * dp
        val ammoTxt = if (s.reloading) "ISI…" else "${s.ammo}/${Rules.MAG_SIZE}"
        text.color = if (s.ammo == 0 || s.reloading) Color.rgb(255, 190, 40) else Color.WHITE
        c.drawText(ammoTxt, w - pad, h - pad, text)

        // Papan skor (kanan atas).
        text.textSize = 14 * dp
        text.color = Color.WHITE
        var y = pad + 14 * dp
        val all = (s.others.values + s.me).sortedByDescending { it.kills * 1000 - it.deaths }
        c.drawText("Pemain di WiFi: ${all.size}", w - pad, y, text)
        for (pl in all.take(8)) {
            y += 20 * dp
            text.color = if (pl === s.me) Color.rgb(255, 220, 90) else if (pl.hp <= 0) Color.GRAY else Color.WHITE
            c.drawText("#${pl.id} ${pl.name}  K${pl.kills} M${pl.deaths}", w - pad, y, text)
        }

        // Kabar tembakan (kiri atas).
        text.textAlign = Paint.Align.LEFT
        y = pad + 14 * dp
        for ((msg, at) in s.feed) {
            if (now - at > 6000) continue
            text.color = Color.WHITE
            c.drawText(msg, pad, y, text)
            y += 20 * dp
        }
        if (status.isNotEmpty()) {
            text.color = Color.rgb(255, 190, 40)
            c.drawText(status, pad, y + 4 * dp, text)
        }

        // Layar tumbang.
        if (!s.alive) {
            p.color = Color.argb(160, 60, 0, 0)
            c.drawRect(0f, 0f, w, h, p)
            text.textAlign = Paint.Align.CENTER
            text.color = Color.WHITE
            text.textSize = 34 * dp
            c.drawText("KAMU TUMBANG", cx, cy - 10 * dp, text)
            text.textSize = 18 * dp
            val sec = ((s.deadUntil - now) / 1000) + 1
            c.drawText("Hidup lagi dalam $sec detik", cx, cy + 24 * dp, text)
        }
    }
}
