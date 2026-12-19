package id.agrotik.artembak

import org.json.JSONObject

/** Aturan permainan. Semua angka di sini agar mudah diatur. */
object Rules {
    const val MAX_HP = 100
    const val DAMAGE = 25            // 4 tembakan = tumbang
    const val MAG_SIZE = 12
    const val RELOAD_MS = 2000L
    const val FIRE_GAP_MS = 250L
    const val RESPAWN_MS = 8000L
    const val LOCK_VALID_MS = 350L   // target di bidikan dianggap masih terkunci selama ini
    const val PLAYER_TIMEOUT_MS = 6000L
    const val QR_PREFIX = "ARTAG:"
}

data class Player(
    val id: Int,
    var name: String,
    var hp: Int = Rules.MAX_HP,
    var kills: Int = 0,
    var deaths: Int = 0,
    var lastSeen: Long = System.currentTimeMillis(),
)

/**
 * Status permainan di HP ini. Tiap HP berwenang atas nyawanya sendiri: tembakan dikirim ke target,
 * target yang mengurangi HP-nya dan mengumumkan bila tumbang. Jadi tidak perlu server/host.
 */
class GameState(val me: Player, private val net: LanNet) {
    val others = linkedMapOf<Int, Player>()
    val feed = ArrayDeque<Pair<String, Long>>()
    var ammo = Rules.MAG_SIZE
    var reloadingUntil = 0L
    var deadUntil = 0L
    var lastShot = 0L
    var lastHitTakenAt = 0L
    var lastHitGivenAt = 0L
    var duplicateIdWarning = false
    private var seq = 0
    private val seenHits = HashSet<String>()

    /** Dipanggil saat HP ini tertembak (untuk getar/suara). */
    var onHitTaken: ((byName: String) -> Unit)? = null
    var onKill: ((victimName: String) -> Unit)? = null

    val alive get() = System.currentTimeMillis() >= deadUntil
    val reloading get() = System.currentTimeMillis() < reloadingUntil

    fun nameOf(id: Int) = if (id == me.id) me.name else others[id]?.name ?: "#$id"

    fun addFeed(text: String) {
        feed.addFirst(text to System.currentTimeMillis())
        while (feed.size > 5) feed.removeLast()
    }

    fun heartbeat() {
        val now = System.currentTimeMillis()
        if (!alive) me.hp = 0 else if (me.hp <= 0) me.hp = Rules.MAX_HP
        net.send(
            JSONObject().put("t", "st").put("id", me.id).put("n", me.name)
                .put("hp", me.hp).put("k", me.kills).put("d", me.deaths)
        )
        others.values.removeAll { now - it.lastSeen > Rules.PLAYER_TIMEOUT_MS }
    }

    fun startReload() {
        if (reloading || ammo == Rules.MAG_SIZE) return
        reloadingUntil = System.currentTimeMillis() + Rules.RELOAD_MS
    }

    fun tick() {
        if (reloadingUntil != 0L && !reloading) {
            reloadingUntil = 0L
            ammo = Rules.MAG_SIZE
        }
    }

    /** @return hasil tembakan: null = tidak bisa menembak; -1 = meleset; id target bila kena. */
    fun fire(lockedTarget: Int?): Int? {
        val now = System.currentTimeMillis()
        if (!alive || reloading || now - lastShot < Rules.FIRE_GAP_MS) return null
        if (ammo <= 0) { startReload(); return null }
        ammo--
        lastShot = now
        if (ammo == 0) startReload()
        if (lockedTarget == null || lockedTarget == me.id) return -1
        seq++
        net.send(
            JSONObject().put("t", "hit").put("from", me.id).put("to", lockedTarget)
                .put("dmg", Rules.DAMAGE).put("s", seq),
            repeat = 3,
        )
        lastHitGivenAt = now
        return lockedTarget
    }

    fun handle(msg: JSONObject) {
        val now = System.currentTimeMillis()
        when (msg.optString("t")) {
            "st" -> {
                val id = msg.optInt("id", -1)
                if (id < 0) return
                if (id == me.id) { duplicateIdWarning = true; return }
                val p = others.getOrPut(id) {
                    addFeed("${msg.optString("n")} bergabung"); Player(id, msg.optString("n"))
                }
                p.name = msg.optString("n", p.name)
                p.hp = msg.optInt("hp", p.hp)
                p.kills = msg.optInt("k", p.kills)
                p.deaths = msg.optInt("d", p.deaths)
                p.lastSeen = now
            }
            "hit" -> {
                val from = msg.optInt("from")
                val key = "$from:${msg.optInt("s")}:${msg.optString("u")}"
                if (msg.optInt("to") != me.id || !seenHits.add(key)) return
                if (seenHits.size > 500) seenHits.clear()
                if (!alive) return
                me.hp = (me.hp - msg.optInt("dmg", Rules.DAMAGE)).coerceAtLeast(0)
                lastHitTakenAt = now
                onHitTaken?.invoke(nameOf(from))
                if (me.hp == 0) {
                    me.deaths++
                    deadUntil = now + Rules.RESPAWN_MS
                    ammo = Rules.MAG_SIZE
                    reloadingUntil = 0L
                    addFeed("${nameOf(from)} ▸ ${me.name}")
                    net.send(JSONObject().put("t", "kill").put("v", me.id).put("by", from).put("nd", me.deaths), repeat = 3)
                    heartbeat()
                }
            }
            "kill" -> {
                val key = "kill:${msg.optString("u")}:${msg.optInt("nd")}"
                if (!seenHits.add(key)) return
                val by = msg.optInt("by")
                val v = msg.optInt("v")
                addFeed("${nameOf(by)} ▸ ${nameOf(v)}")
                if (by == me.id) {
                    me.kills++
                    onKill?.invoke(nameOf(v))
                }
            }
        }
    }
}
