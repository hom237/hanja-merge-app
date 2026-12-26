package com.hanjamerge.app.game

import com.hanjamerge.app.data.HanjaChar
import com.hanjamerge.app.data.HanjaData
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 보드 위 카드 하나 (웹 S.tiles 항목). x·y 는 보드 왼쪽 위 기준 dp */
@Serializable
data class Tile(val id: Int, val c: String, val x: Float, val y: Float)

/** 쓰는 중인 힌트: lv 1 = 뜻 + 부품 하나, 2 = 부품 둘 */
@Serializable
data class Hint(val c: String, val lv: Int)

/**
 * 게임 기록 (웹 S 와 같은 모양 — 5단계에서 옛 기록을 그대로 옮기려고).
 * 단어장·간격 반복은 Room 에 따로 있음.
 */
@Serializable
data class GameSave(
    val v: Int = 2,
    val owned: List<String> = emptyList(),
    val stage: Int = 0,
    val tiles: List<Tile> = emptyList(),
    val first: Boolean = true,
    val hintN: Int = 3,
    val hintProg: Int = 0,
    val hint: Hint? = null,
    val bpSort: String = "rad",
    val bpFold: Set<String> = emptySet(),
)

/** 합성 결과 */
sealed interface Outcome {
    /** 합쳐짐 */
    data class Merge(val res: String) : Outcome
    /** 같은 재료로 여러 글자 → 고르기 */
    data class Pick(val opts: List<String>) : Outcome
    /** 튕겨 나감: dir = 대상 카드의 어느 쪽으로(L·R·T·B), msg = 안내, buzz = 진동 */
    data class Bounce(val dir: String, val msg: String?, val buzz: Boolean) : Outcome
}

/**
 * 합성 보드 규칙 — 웹 game.js 의 relDir·reqOf·fitDir·lookalike·merge·힌트·단계 해방을 그대로 옮김.
 * 안드로이드 없이 테스트됨 (GameRulesTest: 웹 코드와 같은 판정·문구).
 */
class Rules(val d: HanjaData) {
    /** 재료 두 개 → 만들 수 있는 글자들 (웹 RECIPES, COMP 순서) */
    val recipes: Map<String, List<String>> = LinkedHashMap<String, MutableList<String>>().also { m ->
        d.comps.forEach { x -> m.getOrPut(pkey(x.p!![0], x.p[1])) { mutableListOf() }.add(x.c) }
    }

    fun ko(c: String) = d[c]?.ko ?: c
    fun cstage(c: String) = d[c]?.stage ?: 99
    /** 대표 읽기: 훈독 첫 번째(오쿠리가나 뺌), 없으면 음독 첫 번째 (웹 furi) */
    fun furi(c: String): String { val x = d[c] ?: return ""; val k = x.kun.split('・')[0]; return if (k.isNotEmpty()) k.split('.')[0] else x.on.split('・')[0] }

    // ── 방향 ─────────────────────────────────────────────
    /** 끌어온 카드(a)가 대상(b)의 어느 쪽에 놓였나: 가운데 C · L·R·T·B */
    fun relDir(ax: Float, ay: Float, bx: Float, by: Float): String {
        val dx = ax - bx; val dy = ay - by
        if (max(abs(dx), abs(dy)) < TW * 0.28f) return "C"
        return if (abs(dx) >= abs(dy)) (if (dx < 0) "L" else "R") else (if (dy < 0) "T" else "B")
    }

    /** 글자 c 에서 재료 part 가 붙는 자리 (L·R·T·B·O·I, 같은 재료 둘이면 두 자리 모두) */
    fun reqOf(c: String, part: String): String {
        val x = d[c] ?: return ""; val P = x.pos ?: return ""; val p = x.p ?: return ""
        if (P.size < 2) return ""
        return if (p[0] == p[1]) P[0] + P[1] else if (p[0] == part) P[0] else P[1]
    }

    /** yes 맞는 방향 · no 틀린 방향 · center 가운데에 놓음(방향 안 따짐) · any 자리 정보 없음 */
    fun fitDir(c: String, part: String, rel: String): String {
        val q = reqOf(c, part)
        if (q.isEmpty()) return "any"
        if (rel == "C") return if (q.contains('O') || q.contains('I')) "yes" else "center"
        return if (q.contains(rel)) "yes" else "no"
    }

    /** 받침 있으면 a, 없으면 b (을/를 · 이/가 · 과/와) */
    fun josa(c: String, a: String, b: String): String {
        val e = d[c]?.eum ?: return b
        if (e.isEmpty()) return b
        val k = e[0].code - 0xAC00
        return if (k in 0 until 11172 && k % 28 != 0) a else b
    }

    /** 헷갈리는 부품(土↔士, 八↔儿, 日↔冃)을 잘못 쓴 것 같으면 짚어 줌. 만들어질 글자는 안 밝힘 */
    fun lookalike(a: String, b: String, rel: String?): String {
        for ((x, y, swapA) in listOf(Triple(a, b, true), Triple(b, a, false))) for (alt in LOOK[x].orEmpty()) {
            val L = recipes[pkey(alt, y)].orEmpty()
            if (L.isEmpty()) continue
            val part = if (swapA) alt else a
            val fit = L.any { fitDir(it, part, rel ?: "C") in listOf("yes", "any") }
            if (fit && d[alt] != null) return "헷갈리는 부품이에요! $x(${ko(x)}) 대신 $alt(${ko(alt)})${josa(alt, "을", "를")} 쓰면 합쳐져요"
        }
        return ""
    }

    private fun where(opts: List<String>, a: String) =
        opts.flatMap { c -> reqOf(c, a).map { DIRKO[it.toString()] } }.filterNotNull().distinct().joinToString(" 또는 ")

    /**
     * 카드 a 를 b 에 놓았을 때 (웹 merge). rel = 놓은 방향, near = 맞닿게만 놓음(겹치지 않음).
     * 맞닿게 놓았는데 그 방향으로 안 되면 이유를 알려 주며 튕겨 냄 · 정중앙에 겹치면 방향을 안 따짐
     */
    fun merge(a: String, b: String, rel: String, near: Boolean, relAB: String = rel): Outcome {
        val opts = recipes[pkey(a, b)].orEmpty()
        fun go(L: List<String>) = if (L.size > 1) Outcome.Pick(L) else Outcome.Merge(L[0])
        if (near) {
            val ok = opts.filter { fitDir(it, a, rel) in listOf("yes", "any") }
            if (ok.isNotEmpty()) return go(ok)
            val lk = lookalike(a, b, rel)
            if (opts.isNotEmpty()) return Outcome.Bounce(rel, "이 방향으로는 안 돼요. $a${josa(a, "을", "를")} ${b}의 ${where(opts, a)}에 붙여 보세요" + (if (lk.isNotEmpty()) "\n$lk" else ""), false)
            if (lk.isNotEmpty()) return Outcome.Bounce(rel, lk, false)
            return Outcome.Bounce(rel, "$a + $b 는 합쳐지지 않아요", false)
        }
        if (rel.isNotEmpty() && opts.isNotEmpty()) {
            val f = opts.map { fitDir(it, a, rel) }
            val yes = opts.filterIndexed { i, _ -> f[i] == "yes" }; val any = opts.filterIndexed { i, _ -> f[i] == "any" }
            if (yes.isNotEmpty()) return go(yes)
            if (any.isNotEmpty()) return go(any)
            if (rel == "C") return go(opts)
            val lk = lookalike(a, b, rel)
            return Outcome.Bounce(rel, "방향이 달라요! $a${josa(a, "을", "를")} ${b}의 ${where(opts, a)}에 붙여 보세요" + (if (lk.isNotEmpty()) "\n$lk" else ""), true)
        }
        if (opts.size > 1) return Outcome.Pick(opts)
        if (opts.isEmpty()) {
            val dd = relAB
            return Outcome.Bounce(if (dd == "C") "R" else dd, lookalike(a, b, rel).ifEmpty { "$a + $b 는 합쳐지지 않아요" }, true)
        }
        return Outcome.Merge(opts[0])
    }

    /** 끄는 카드 c 와 합칠 수 있는 카드인가: null 아님 = 짝, true = 아직 못 만든 새 한자가 나옴 (웹 mateOn) */
    fun mate(a: String, b: String, owned: Set<String>): Boolean? {
        val r = recipes[pkey(a, b)]
        if (r.isNullOrEmpty()) return null
        return r.any { it !in owned }
    }

    // ── 진행 ─────────────────────────────────────────────
    fun fresh() = GameSave(owned = d.stages[0].r)

    fun compCount(owned: Collection<String>) = owned.count { d[it]?.let { x -> !x.base && x.p != null } == true }

    /** 합성 수가 다음 단계 기준을 넘으면 해방 + 그 단계 기본 카드 넣기 (웹 syncStages). 새로 연 단계들 */
    fun syncStages(s: GameSave): Pair<GameSave, List<Int>> {
        var stage = s.stage; val owned = s.owned.toMutableList(); val have = owned.toHashSet(); val newly = ArrayList<Int>()
        while (stage + 1 < d.stages.size && compCount(owned) >= d.stages[stage + 1].need) {
            stage++
            d.stages[stage].r.forEach { if (have.add(it)) owned.add(it) }
            newly.add(stage)
        }
        return s.copy(stage = stage, owned = owned) to newly
    }

    /** 불러올 때: 단계 맞추기 + 나중에 추가한 기본 카드 넣기 + 도감에 없는 글자 빼기 */
    fun normalize(s0: GameSave): GameSave {
        var s = s0.copy(owned = s0.owned.filter { d[it] != null }.distinct(), tiles = s0.tiles.filter { d[it.c] != null })
        s = syncStages(s).first
        val owned = s.owned.toMutableList(); val have = owned.toHashSet()
        for (i in 0..min(s.stage, d.stages.size - 1)) d.stages[i].r.forEach { if (have.add(it)) owned.add(it) }
        return s.copy(owned = owned)
    }

    /** 새 한자를 만들었을 때 (웹 doMerge 의 새 한자 부분 + hintOnNew + syncStages) */
    data class NewResult(val s: GameSave, val newly: List<Int>, val note: Note?)
    /** 위에서 내려오는 힌트 알림 */
    data class Note(val title: String, val sub: String, val act: Boolean)

    fun onNew(s0: GameSave, c: String): NewResult {
        var s = s0.copy(owned = s0.owned + c)
        var done = false; var got = false
        var hint = s.hint; var n = s.hintN; var prog = s.hintProg
        if (hint != null && hint.c == c) { hint = null; done = true }
        if (n < HINT_MAX && ++prog >= HINT_EVERY) { n++; prog = 0; got = true }
        val note = when {
            got -> Note("힌트 1개가 생겼어요!", "${if (done) "힌트 글자도 완성! · " else ""}남은 힌트 $n/$HINT_MAX", true)
            done -> Note("힌트 글자를 만들었어요!", "남은 힌트 $n/$HINT_MAX", false)
            else -> null
        }
        if (n >= HINT_MAX) prog = 0
        s = s.copy(hint = hint, hintN = n, hintProg = prog)
        val (s2, newly) = syncStages(s)
        return NewResult(s2, newly, note)
    }

    // ── 힌트 ─────────────────────────────────────────────
    /** 못 만든 합성 한자 중 두 부품을 모두 가진 것 */
    fun hintable(owned: Set<String>): List<HanjaChar> = d.comps.filter { it.c !in owned && it.p!!.all { p -> p in owned } }
    fun canMake(c: String, owned: Set<String>) = d[c]?.let { !it.base && it.p != null && it.p.all { p -> p in owned } } == true

    /** 먼저 알려 주는 부품: 형성자는 뜻 부분(소리 부분이 아닌 쪽), 아니면 첫 부품 */
    fun freePart(c: String): String {
        val x = d[c]!!; val p = x.p!!
        return if (x.s != null && x.s in p) p.firstOrNull { it != x.s } ?: p[0] else p[0]
    }

    /** 지금 단계에 가까운 것부터, 앞쪽 6개 중 하나 */
    fun hintPick(owned: Set<String>, rnd: () -> Double = Math::random): String? {
        val L = hintable(owned)
        if (L.isEmpty()) return null
        val lo = L.minOf { it.stage }
        val pool = L.filter { it.stage == lo }
        return pool[floor(rnd() * min(pool.size, 6)).toInt()].c
    }

    fun hintMeta(s: GameSave) =
        if (s.hintN >= HINT_MAX) "남은 힌트 ${s.hintN}/$HINT_MAX" else "남은 힌트 ${s.hintN}/$HINT_MAX · 새 한자 ${HINT_EVERY - s.hintProg}자 더 만들면 1개 충전"

    // ── 못 만든 한자 ─────────────────────────────────────────
    fun lockInfo(c: String, s: GameSave): String {
        val st = cstage(c)
        if (st > s.stage && st < d.stages.size) {
            val n = d.stages[st].n
            val k = n.last().code - 0xAC00
            val jo = if (k in 0 until 11172 && k % 28 != 0) "을" else "를"
            return "${st}단계 '$n'$jo 해방해야 해요 (합성 ${max(0, d.stages[st].need - compCount(s.owned))}자 더)"
        }
        return "아직 만들지 않았어요 · 부품을 합성해서 얻어 보세요"
    }

    fun lockShort(c: String, s: GameSave) = if (cstage(c) > s.stage) "🔒 ${cstage(c)}단계" else "🔒 합성"

    /** 단계 해방 안내: 새 부수들 · 새로 만들 수 있게 된 합성 한자 수 */
    fun unlockInfo(stages: List<Int>): Pair<List<String>, Int> =
        stages.flatMap { d.stages[it].r } to d.comps.count { it.stage in stages }

    // ── 보드 ─────────────────────────────────────────────
    /** 정렬: 도감 순서대로 줄 맞추기, 많으면 줄 간격을 좁혀(겹쳐) 넣기 (웹 sortBoard) */
    fun sortBoard(tiles: List<Tile>, bw: Float, top: Float, bottom: Float): List<Tile> {
        val gx = 10f; val gy = 12f
        val cols = max(1, floor((bw - 8 + gx) / (TW + gx)).toInt())
        val x0 = ((bw - (cols * TW + (cols - 1) * gx)) / 2).roundToInt().toFloat()
        val rows = ceil(tiles.size / cols.toFloat()).toInt()
        val fitGy = if (rows > 1) min(gy, (bottom - top - rows * TH) / (rows - 1)) else gy
        val L = tiles.sortedWith(compareBy<Tile>({ cstage(it.c) }, { d.order[it.c] ?: 0 }, { it.id }))
        return L.mapIndexed { i, t -> t.copy(x = x0 + (i % cols) * (TW + gx), y = top + (i / cols) * (TH + max(fitGy, -TH * 0.55f))) }
    }

    companion object {
        const val TW = 66f
        const val TH = 72f
        const val HINT_MAX = 3
        const val HINT_EVERY = 3
        fun pkey(a: String, b: String) = if (a <= b) "$a+$b" else "$b+$a"
        val DIRKO = mapOf("L" to "왼쪽", "R" to "오른쪽", "T" to "위", "B" to "아래", "O" to "바깥(감싸게)", "I" to "안쪽")
        val LOOK = mapOf("土" to listOf("士"), "士" to listOf("土"), "八" to listOf("儿"), "儿" to listOf("八"), "日" to listOf("冃"), "冃" to listOf("日"))
    }
}
