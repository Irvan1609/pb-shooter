package id.agrotik.artembak

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import android.util.Size
import java.util.concurrent.Executors

class GameActivity : ComponentActivity() {
    private lateinit var net: LanNet
    private lateinit var game: GameState
    private lateinit var hud: HudView
    private val ui = Handler(Looper.getMainLooper())
    private val camExec = Executors.newSingleThreadExecutor()
    private val tone by lazy { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }
    @Volatile private var lockedId: Int? = null
    @Volatile private var lockedAt = 0L

    private val loop = object : Runnable {
        var n = 0
        override fun run() {
            game.tick()
            if (n++ % 20 == 0) game.heartbeat() // tiap ±1 detik
            val now = System.currentTimeMillis()
            hud.lockedId = if (now - lockedAt < Rules.LOCK_VALID_MS) lockedId else null
            hud.status = if (game.duplicateIdWarning) "Nomor #${game.me.id} dipakai pemain lain! Ganti nomor." else ""
            hud.invalidate()
            ui.postDelayed(this, 50)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val id = intent.getIntExtra("id", 1)
        val name = intent.getStringExtra("name") ?: "Pemain"

        net = LanNet(this) { game.handle(it) }
        game = GameState(Player(id, name), net)
        game.onHitTaken = { by ->
            vibrate(180)
            tone.startTone(ToneGenerator.TONE_SUP_ERROR, 150)
            if (!game.alive) Toast.makeText(this, "Ditembak $by", Toast.LENGTH_SHORT).show()
        }
        game.onKill = { victim ->
            vibrate(60)
            tone.startTone(ToneGenerator.TONE_PROP_ACK, 200)
            Toast.makeText(this, "Kamu menumbangkan $victim!", Toast.LENGTH_SHORT).show()
        }

        val preview = PreviewView(this).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
        hud = HudView(this).apply { state = game }
        val reload = Button(this).apply {
            text = "ISI ULANG"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.argb(140, 0, 0, 0))
            setOnClickListener { game.startReload() }
        }
        val root = FrameLayout(this)
        root.addView(preview)
        root.addView(hud)
        val d = resources.displayMetrics.density
        root.addView(reload, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply {
            bottomMargin = (56 * d).toInt(); rightMargin = (16 * d).toInt()
        })
        // Ketuk di mana saja = tembak.
        hud.setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_DOWN) shoot(); true }
        setContentView(root)

        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera(preview)
        } else {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
        }
        net.start()
        ui.post(loop)
    }

    override fun onRequestPermissionsResult(rc: Int, perms: Array<String>, res: IntArray) {
        super.onRequestPermissionsResult(rc, perms, res)
        if (res.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            recreate()
        } else {
            Toast.makeText(this, "Izin kamera diperlukan untuk bermain", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private fun startCamera(preview: PreviewView) {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val provider = future.get()
            val pv = Preview.Builder().build().also { it.surfaceProvider = preview.surfaceProvider }
            val analyzer = TargetAnalyzer { tid ->
                if (tid != null) { lockedId = tid; lockedAt = System.currentTimeMillis() }
            }
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder().setResolutionStrategy(
                        ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                    ).build()
                )
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build().also { it.setAnalyzer(camExec, analyzer) }
            try {
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, pv, analysis)
            } catch (e: Exception) {
                Toast.makeText(this, "Kamera gagal dibuka: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }, mainExecutor)
    }

    private fun shoot() {
        val target = if (System.currentTimeMillis() - lockedAt < Rules.LOCK_VALID_MS) lockedId else null
        val r = game.fire(target) ?: run {
            if (game.alive && game.ammo == 0) tone.startTone(ToneGenerator.TONE_PROP_NACK, 80)
            return
        }
        tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 60)
        vibrate(if (r >= 0) 40 else 15)
    }

    // Tombol volume: turun = tembak, naik = isi ulang.
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_VOLUME_DOWN -> { if (event.repeatCount == 0) shoot(); true }
        KeyEvent.KEYCODE_VOLUME_UP -> { game.startReload(); true }
        else -> super.onKeyDown(keyCode, event)
    }

    @Suppress("DEPRECATION")
    private fun vibrate(ms: Long) {
        val v = getSystemService(VIBRATOR_SERVICE) as? Vibrator ?: return
        if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        else v.vibrate(ms)
    }

    override fun onDestroy() {
        ui.removeCallbacks(loop)
        net.stop()
        camExec.shutdown()
        tone.release()
        super.onDestroy()
    }
}
