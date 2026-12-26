package com.hanjamerge.app.game

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** 합성 터지는 반짝이 하나 */
class Burst(val x: Float, val y: Float, val id: Long)

/**
 * 합성 보드 (웹 보드·타일·dragTile·bounceOff·doMerge 를 옮김). 화면에 붙어 있는 동안만 살아 있고, 카드는 GameStore 에 저장.
 * 좌표는 보드 왼쪽 위 기준 dp. 카드 크기 66×72 (웹과 같음).
 */
@Stable
class Board(
    private val store: GameStore,
    val rules: Rules,
    private val haptic: Haptic,
    private val scope: CoroutineScope,
    private val toast: (String) -> Unit,
    private val onDetail: (String, String) -> Unit,   // (글자, board|new)
) {
    val TW = Rules.TW; val TH = Rules.TH

    /** 보드 카드 (뒤에 있을수록 위) */
    val tiles = mutableStateListOf<Tile>()
    private var seq = 1

    // 보드 크기 (화면이 알려 줌)
    var bw = 360f; var bh = 640f
    /** 위 줄(도감 버튼) 아래 · 아래 버튼 줄 위 */
    var top = 60f; var bottomPad = 110f

    /** 카드마다 잠깐 보이는 밀림 (튕김·정렬 미끄러짐) */
    val nudge = mutableStateMapOf<Int, Offset>()
    /** 막 생긴 카드 (톡 커지며 나타남) */
    val born = mutableStateMapOf<Int, Long>()
    val bursts = mutableStateListOf<Burst>()
    /** 끄는 카드와 합칠 수 있는 카드: true = 새 한자가 나옴 ✨ */
    val mates = mutableStateMapOf<Int, Boolean>()
    var mateOn = true

    // 열린 창
    var pick by mutableStateOf<Triple<Int, Int, List<String>>?>(null)
    var menuAt by mutableStateOf<Offset?>(null)
    var askClear by mutableStateOf(false)

    fun load(s: GameSave) {
        tiles.clear(); tiles.addAll(s.tiles)
        seq = (s.tiles.maxOfOrNull { it.id } ?: 0) + 1
    }

    private fun save() { val L = tiles.toList(); store.update { it.copy(tiles = L) } }

    fun clamp(t: Tile, free: Boolean = false) = t.copy(
        x = max(4f, min(bw - TW - 4, t.x)),
        y = max(top, min(bh - TH - (if (free) 4f else bottomPad), t.y)),
    )

    fun tileOf(id: Int) = tiles.firstOrNull { it.id == id }
    private fun put(t: Tile) { val i = tiles.indexOfFirst { it.id == t.id }; if (i >= 0) tiles[i] = t }
    private fun toFront(id: Int) { val i = tiles.indexOfFirst { it.id == id }; if (i >= 0 && i != tiles.size - 1) tiles.add(tiles.removeAt(i)) }

    fun addTile(c: String, x: Float? = null, y: Float? = null, pop: Boolean = true): Tile {
        val t = clamp(Tile(seq++, c, x ?: (bw / 2 - TW / 2 + (Random.nextFloat() * 120 - 60)), y ?: (bh * 0.42f + (Random.nextFloat() * 100 - 50))))
        tiles.add(t)
        if (pop) born[t.id] = System.nanoTime()
        save()
        return t
    }

    private fun removeTile(id: Int) { tiles.removeAll { it.id == id }; mates.remove(id); nudge.remove(id) }

    /** 첫 실행: 木 두 장과 火 한 장 (웹 seedBoard) */
    fun seed(s: GameSave) {
        if (!s.first) return
        store.update { it.copy(first = false) }
        val cx = bw / 2; val y = max(top + 40, bh * 0.22f)
        addTile("木", cx - TW - 26, y, false); addTile("木", cx + 26, y + 8, false); addTile("火", cx - TW / 2, bh * 0.68f, false)
        scope.launch { delay(600); toast("木을 다른 木 위로 끌어 겹쳐 보세요!") }
    }

    // ── 끌기 ────────────────────────────────────────────────
    /** 합칠 대상: 겹치거나(중심 48dp 안), 옆·위아래로 면이 맞닿을 만큼 가까운 카드 */
    private fun nearest(t: Tile, skip: Int?): Tile? {
        var best: Tile? = null; var bd = 1e9f
        for (o in tiles) {
            if (o.id == t.id || o.id == skip) continue
            val dx = abs(o.x - t.x); val dy = abs(o.y - t.y); val d = hypot(dx, dy)
            val ok = d < 48 || (dx < TW + 18 && dy < TH * 0.6f) || (dy < TH + 18 && dx < TW * 0.6f)
            if (ok && d < bd) { bd = d; best = o }
        }
        return best
    }

    private fun snapPos(b: Tile, d: String): Offset = when (d) {
        "L" -> Offset(b.x - TW + 2, b.y); "R" -> Offset(b.x + TW - 2, b.y)
        "T" -> Offset(b.x, b.y - TH + 2); "B" -> Offset(b.x, b.y + TH - 2)
        else -> Offset(b.x, b.y)
    }

    /** 끄는 중인 카드와 붙은 카드의 화면 모습 (스프링으로 따라감) */
    var dragId by mutableStateOf<Int?>(null); private set
    var cx by mutableStateOf(0f); private set
    var cy by mutableStateOf(0f); private set
    var gT by mutableStateOf<Int?>(null); private set
    var gD by mutableStateOf<String?>(null); private set
    var tox by mutableStateOf(0f); private set
    var toy by mutableStateOf(0f); private set
    var sq by mutableStateOf(0f); private set
    var wobId by mutableStateOf<Int?>(null); private set
    var wobX by mutableStateOf(0f); private set
    var wobY by mutableStateOf(0f); private set
    var overTrash by mutableStateOf(false)
    var dragging by mutableStateOf(false); private set
    private var vx = 0f; private var vy = 0f; private var vs = 0f; private var tvx = 0f; private var tvy = 0f
    private var wvx = 0f; private var wvy = 0f
    private var relax = false
    private var loop: Job? = null
    private var skip: Int? = null
    private var src: Int? = null
    private var target: Int? = null
    private var moved = false

    /** 끄는 카드·붙은 카드 크기 (눌림) */
    val squish: Pair<Float, Float> get() { val hz = gD == "L" || gD == "R"; return if (hz) (1 - sq) to (1 + sq * .6f) else (1 + sq * .6f) to (1 - sq) }

    private fun cur() = dragId?.let { tileOf(it) }

    private fun glue(tg: Tile, d: String) {
        gT = tg.id; gD = d
        if (wobId == tg.id) { wobId = null }
        if (d != "C") {
            toFront(tg.id); toFront(dragId!!)
            val o = OUTV[d]!!; tvx = -o[0] * 3.2f; tvy = -o[1] * 3.2f; vs = .055f   // 부딪힌 쪽으로 살짝 밀리고 둘 다 눌림
        }
        haptic.light()
    }

    private fun unglue(peel: Boolean) {
        val g = gT ?: return
        val gd = gD
        if (peel && gd != null && gd != "C") { val o = OUTV[gd]!!; wobId = g; wobX = tox; wobY = toy; wvx = o[0] * 3; wvy = o[1] * 3 }   // 떼어 낼 때 끌려왔다 돌아감
        gT = null; gD = null; tox = 0f; toy = 0f; tvx = 0f; tvy = 0f; sq = 0f; vs = 0f; relax = true
    }

    private fun goal(t: Tile): Pair<Float, Float> {
        val g = gT?.let { tileOf(it) } ?: return t.x to t.y
        val gd = gD ?: return t.x to t.y
        if (gd == "C") return (g.x + (t.x - g.x) * .5f) to (g.y + (t.y - g.y) * .5f)
        val s = snapPos(g, gd); val o = OUTV[gd]!!
        val dx = t.x - s.x; val dy = t.y - s.y; val a = dx * o[0] + dy * o[1]; val px = dx - a * o[0]; val py = dy - a * o[1]
        val k = if (a < 0) GOO_IN else GOO_OUT
        return (s.x + o[0] * a * k + px * GOO_SIDE) to (s.y + o[1] * a * k + py * GOO_SIDE)
    }

    /** 한 프레임: 스프링 계산. 아직 움직이는 중이면 true (웹 step) */
    private fun step(): Boolean {
        val t = cur() ?: return false
        val (gx, gy) = goal(t)
        if (gT == null && !relax) { cx = gx; cy = gy; vx = 0f; vy = 0f }
        else {
            val k = if (gT != null) .3f else .38f; val dmp = if (gT != null) .62f else .55f
            vx = vx * dmp + (gx - cx) * k; vy = vy * dmp + (gy - cy) * k; cx += vx; cy += vy
            if (gT == null && hypot(gx - cx, gy - cy) < .6f && hypot(vx, vy) < .6f) { relax = false; cx = gx; cy = gy }
        }
        var busy = relax || (gT != null && (hypot(gx - cx, gy - cy) > .3f || hypot(vx, vy) > .3f))
        if (wobId != null) {
            wvx = wvx * .7f - wobX * .3f; wvy = wvy * .7f - wobY * .3f; wobX += wvx; wobY += wvy
            if (hypot(hypot(wobX, wobY), hypot(wvx, wvy)) < .15f) wobId = null else busy = true
        }
        if (gT != null && gD != "C") {
            tvx = tvx * .68f - tox * .3f; tvy = tvy * .68f - toy * .3f; tox += tvx; toy += tvy; vs = vs * .7f - sq * .3f; sq += vs
            if (abs(sq) > .002f || abs(vs) > .002f || hypot(hypot(tox, toy), hypot(tvx, tvy)) > .15f) busy = true
        }
        return busy
    }

    private fun kick() {
        if (loop?.isActive == true) return
        loop = scope.launch { while (true) { var more = false; withFrameNanos { more = step() }; if (!more && !dragging) break; if (!more) delay(1) } }
    }

    /** 손가락이 카드에 닿음. 반환: 이 카드 (없으면 null = 빈 곳) */
    fun hit(x: Float, y: Float): Tile? = tiles.lastOrNull { x >= it.x && x <= it.x + TW && y >= it.y && y <= it.y + TH }

    private var ox = 0f; private var oy = 0f

    fun start(t: Tile, fx: Float, fy: Float, copyOf: Int? = null) {
        dragId = t.id; src = copyOf; skip = copyOf; target = null; moved = false
        ox = fx - t.x; oy = fy - t.y; cx = t.x; cy = t.y; vx = 0f; vy = 0f; relax = false
        toFront(t.id)
        dragging = true
        kick()
    }

    /** 꾹 눌러 복사: 같은 자리에 복사본 → 손가락을 따라감 */
    fun duplicate(fx: Float, fy: Float) {
        val t = cur() ?: return
        haptic.medium()
        dragging = false; dragId = null
        val c = addTile(t.c, t.x, t.y)
        toast("${t.c} 복사!")
        start(c, fx, fy, copyOf = t.id)
    }

    val isCopy get() = src != null

    fun move(fx: Float, fy: Float) {
        var t = cur() ?: return
        if (!moved) { moved = true; showMates(t) }
        t = clamp(t.copy(x = fx - ox, y = fy - oy), free = true); put(t)
        skip?.let { s -> tileOf(s)?.let { o -> if (abs(t.x - o.x) >= TW * .8f || abs(t.y - o.y) >= TH * .8f) skip = null } ?: run { skip = null } }   // 원본에서 벗어나면 그때부터 원본과도 합칠 수 있음
        var nt = nearest(t, skip); var d = nt?.let { rules.relDir(t.x, t.y, it.x, it.y) }
        val g = gT?.let { tileOf(it) }
        val gd0 = gD
        if (g != null && gd0 != null && gd0 != "C" && (nt == null || nt.id == g.id) && d != "C") {   // 붙은 뒤엔 조금 멀어져도 버팀
            val s = snapPos(g, gd0); if (hypot(t.x - s.x, t.y - s.y) < GOO_STICK) { nt = g; d = gd0 }
        }
        target = nt?.id
        if (target != gT || d != gD) { unglue(true); val n2 = nt; val d2 = d; if (n2 != null && d2 != null) glue(n2, d2) }
        kick()
    }

    private fun showMates(t: Tile) {
        if (!mateOn) return
        val owned = store.s.value?.owned?.toHashSet() ?: return
        tiles.forEach { o -> if (o.id != t.id) rules.mate(t.c, o.c, owned)?.let { mates[o.id] = it } }
    }

    /** 손을 뗌. tap = 움직이지 않음 */
    fun end(cancel: Boolean = false) {
        val t = cur() ?: run { dragging = false; return }
        mates.clear()
        val gd = gD; val tg = target?.let { tileOf(it) }
        unglue(false); relax = false; wobId = null
        dragging = false; dragId = null
        val trash = overTrash; overTrash = false
        val s0 = src?.let { tileOf(it) }
        if (s0 != null && (!moved || skip != null)) {   // 복사본을 원본 위에 두고 떼면 옆으로 비켜 줌
            val d = rules.relDir(t.x, t.y, s0.x, s0.y); bounceOff(t, s0, if (d == "C") "R" else d); save(); return
        }
        if (!moved) { if (!cancel && src == null) onDetail(t.c, "board"); return }
        if (trash) { removeTile(t.id); haptic.light(); save(); return }
        if (tg != null) {
            val rel = gd ?: rules.relDir(t.x, t.y, tg.x, tg.y)
            var a = t
            if (rel != "C") { val sp = snapPos(tg, rel); a = t.copy(x = sp.x, y = sp.y); put(a) }   // 붙인 자리에 가지런히 남김(합성 안 될 때)
            merge(a, tg, rel, rel != "C")
        } else {
            val c = clamp(t)
            if (c.y != t.y) glide(t, c)   // 버튼 영역에 놓으면 살짝 위로
            put(c)
        }
        save()
    }

    private fun glide(from: Tile, to: Tile, ms: Int = 250) {
        val id = to.id
        val a = Animatable(Offset(from.x - to.x, from.y - to.y), Offset.VectorConverter)
        nudge[id] = a.value
        scope.launch { a.animateTo(Offset.Zero, tween(ms, easing = LinearOutSlowInEasing)) { nudge[id] = value }; nudge.remove(id) }
    }

    /** 합성 안 될 때: 대상 카드의 d쪽으로 살짝 떨어지게 튕겨 냄(대상 카드는 반대로 움찔) */
    private fun bounceOff(a: Tile, b: Tile, d: String) {
        val o = OUTV[d] ?: OUTV["R"]!!; val GAP = 20f
        fun place(o: FloatArray, from: Tile): Tile = clamp(if (o[0] != 0f) from.copy(x = b.x + o[0] * (TW + GAP)) else from.copy(y = b.y + o[1] * (TH + GAP)))
        var n = place(o, a)
        if (abs(n.x - b.x) < TW && abs(n.y - b.y) < TH) n = place(floatArrayOf(-o[0], -o[1]), n)   // 보드 끝이라 못 가면 반대쪽으로
        put(n)
        val L = hypot(n.x - a.x, n.y - a.y).takeIf { it > 0 } ?: 1f; val ux = (n.x - a.x) / L; val uy = (n.y - a.y) / L
        val an = Animatable(Offset(a.x - n.x, a.y - n.y), Offset.VectorConverter)
        nudge[n.id] = an.value
        scope.launch {   // 휙 튕겨 나갔다 살짝 돌아와 멈춤
            an.animateTo(Offset.Zero, keyframes {
                durationMillis = 420
                Offset(ux * 12, uy * 12) at 168 using CubicBezierEasing(.15f, .8f, .3f, 1f)
                Offset(-ux * 3, -uy * 3) at 302 using FastOutSlowInEasing
            }) { nudge[n.id] = value }
            nudge.remove(n.id)
        }
        val bn = Animatable(Offset.Zero, Offset.VectorConverter)
        scope.launch {
            bn.animateTo(Offset.Zero, keyframes { durationMillis = 300; Offset(-o[0] * 6, -o[1] * 6) at 150 }) { if (b.id != n.id) nudge[b.id] = value }
            nudge.remove(b.id)
        }
    }

    private fun merge(a: Tile, b: Tile, rel: String, near: Boolean) {
        when (val r = rules.merge(a.c, b.c, rel, near, rules.relDir(a.x, a.y, b.x, b.y))) {
            is Outcome.Merge -> doMerge(a.id, b.id, r.res)
            is Outcome.Pick -> pick = Triple(a.id, b.id, r.opts)
            is Outcome.Bounce -> { bounceOff(a, b, r.dir); if (r.buzz) haptic.light(); r.msg?.let(toast) }
        }
    }

    fun doMerge(aId: Int, bId: Int, res: String) {
        val a = tileOf(aId) ?: return; val b = tileOf(bId) ?: return
        val x = b.x; val y = b.y
        removeTile(a.id); removeTile(b.id)
        addTile(res, x, y)
        bursts.add(Burst(x + TW / 2, y + TH / 2, System.nanoTime()))
        scope.launch { delay(700); bursts.removeAll { System.nanoTime() - it.id > 600_000_000 } }
        haptic.heavy()
        val s = store.s.value ?: return
        if (res !in s.owned) {
            val nr = rules.onNew(s, res)
            store.update { nr.s.copy(tiles = tiles.toList()) }
            store.pendingUnlock.value = nr.newly
            store.pendingNote.value = nr.note
            scope.launch { delay(420); onDetail(res, "new") }
        } else toast("${a.c} + ${b.c} = $res ${rules.ko(res)}")
    }

    // ── 정리 · 비우기 ─────────────────────────────────────────
    fun sort(pillBottom: Float) {
        if (tiles.size < 2) { toast("정렬할 한자가 없어요"); return }
        val t0 = max(top + 8, pillBottom + 12)
        val L = rules.sortBoard(tiles.toList(), bw, t0, bh - bottomPad)
        val old = tiles.associateBy { it.id }
        tiles.clear(); tiles.addAll(L.map { clamp(it) })
        tiles.forEach { n -> old[n.id]?.let { glide(it, n, 360) } }
        save(); haptic.light()
    }

    fun clear() { tiles.clear(); mates.clear(); nudge.clear(); save() }

    /** 상세·한자 쓰기에서 꺼낸 글자 */
    fun addFromOutside(cs: List<String>) {
        cs.forEach { addTile(it) }
        if (cs.isNotEmpty()) haptic.medium()
    }

    /** 힌트의 「두 글자 보드에 꺼내기」: 이미 보드에 있는 부품은 그대로 두고, 없는 부품만 그 옆 빈자리에 */
    fun spawnHint(c: String) {
        val x = rules.d[c] ?: return; val p = x.p ?: return
        val cx = bw / 2; val y = max(top + 40, bh * 0.3f)
        val same = p[0] == p[1]
        val have = if (same) tiles.filter { it.c == p[0] }.take(2).toMutableList() else p.mapNotNull { q -> tiles.firstOrNull { it.c == q } }.toMutableList()
        val miss = if (same) List(max(0, 2 - have.size)) { p[0] } else p.filter { q -> tiles.none { it.c == q } }
        fun free(px: Float, py: Float) = px >= 4 && px <= bw - TW - 4 && py >= top && py <= bh - TH - bottomPad && tiles.none { abs(it.x - px) < TW + 6 && abs(it.y - py) < TH + 6 }
        miss.forEachIndexed { i, q ->
            var px = cx + (if (i > 0) 26f else -TW - 26); var py = y + i * 8
            val a = have.firstOrNull() ?: if (i > 0) tiles.firstOrNull { it.c == miss[0] } else null
            if (a != null) {
                val side = when ((rules.reqOf(c, q).ifEmpty { "R" })[0]) {
                    'L' -> a.x - TW - 20 to a.y; 'T' -> a.x to a.y - TH - 16; 'B' -> a.x to a.y + TH + 16
                    else -> a.x + TW + 20 to a.y
                }
                listOf(side, a.x + TW + 20 to a.y, a.x - TW - 20 to a.y, a.x to a.y + TH + 16, a.x to a.y - TH - 16)
                    .firstOrNull { (u, v) -> free(u, v) }?.let { (u, v) -> px = u; py = v }
            }
            val nt = addTile(q, px, py)
            if (have.isEmpty()) have.add(nt)
        }
        toast("${p[0]}${rules.josa(p[0], "을", "를")} ${p[1]} 위로 끌어 겹쳐 보세요")
    }

    companion object {
        const val GOO_STICK = 50f; const val GOO_OUT = .3f; const val GOO_IN = .12f; const val GOO_SIDE = .2f
        val OUTV = mapOf("L" to floatArrayOf(-1f, 0f), "R" to floatArrayOf(1f, 0f), "T" to floatArrayOf(0f, -1f), "B" to floatArrayOf(0f, 1f))
    }
}
