package com.hanjamerge.app.ink

import com.hanjamerge.app.data.HanjaData
import com.hanjamerge.app.data.KvEntry
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/** 점 하나 (x, y 는 쓰기 칸 기준 0~1) */
typealias Pt = DoubleArray
/** 획 하나 */
typealias Stroke = List<Pt>

/**
 * 손글씨 획 비교 — 웹 game.js 의 '손글씨 인식 v2'(KanjiVG 획 비교)와 써 보기 채점(diagWrite·partSwap)을 그대로 옮김.
 * ML Kit 이 무슨 글자인지 알려 주고, 이 코드는 획수·획순·방향·부품 자리 피드백 + ML Kit 이 모르는 글자 판정을 맡음.
 * 획 데이터: KanjiVG (c) Ulrich Apel, CC BY-SA 3.0
 */
class InkMatch(private val data: HanjaData, kv: Map<String, KvEntry>) {

    private class Box(val cx: Double, val cy: Double, val s: Double)
    private class Tpl(val abs: List<Stroke>, val fit: List<Stroke>, val pre: List<Box>)
    private class Prep(val abs: List<Stroke>, val box: Box, val fit: List<Stroke>)

    /** 정답 획: abs = 칸 기준(0~1), fit = 글자 크기 맞춤 */
    private val tpl: Map<String, Tpl> = kv.mapValues { (_, e) ->
        val a = e.s.map { st -> (st.indices step 2).map { doubleArrayOf(st[it] / 109.0, st[it + 1] / 109.0) } }
        Tpl(a, fitBox(a, 0.1), a.indices.map { k -> sBox(a.subList(0, k + 1)) })
    }

    /** 획수 (웹 STROKES: KanjiVG 획 수, 없으면 0) */
    fun strokes(c: String): Int = tpl[c]?.abs?.size ?: 0
    fun has(c: String) = tpl.containsKey(c)
    /** 획 데이터가 있는 글자 전부 */
    val chars: Set<String> get() = tpl.keys

    data class Cand(val c: String, val d: Double)

    // ── 기본 계산 ──────────────────────────────────────────
    private fun resample(pts: List<Pt>, n: Int = RN): Stroke {
        if (pts.size < 2) return List(n) { pts[0] }
        val seg = DoubleArray(pts.size - 1)
        var L = 0.0
        for (k in 0 until pts.size - 1) { val d = hypot(pts[k + 1][0] - pts[k][0], pts[k + 1][1] - pts[k][1]); seg[k] = d; L += d }
        if (L < 1e-6) return List(n) { pts[0] }
        val out = ArrayList<Pt>(n)
        var acc = 0.0; var k = 0
        for (j in 0 until n) {
            val tg = L * j / (n - 1)
            while (k < seg.size - 1 && acc + seg[k] < tg) { acc += seg[k]; k++ }
            val t = if (seg[k] != 0.0) max(0.0, min(1.0, (tg - acc) / seg[k])) else 0.0
            out.add(doubleArrayOf(pts[k][0] + (pts[k + 1][0] - pts[k][0]) * t, pts[k][1] + (pts[k + 1][1] - pts[k][1]) * t))
        }
        return out
    }

    private fun fitBox(strokes: List<Stroke>, minSize: Double): List<Stroke> {
        var x0 = 1e9; var y0 = 1e9; var x1 = -1e9; var y1 = -1e9
        strokes.forEach { st -> st.forEach { p -> x0 = min(x0, p[0]); y0 = min(y0, p[1]); x1 = max(x1, p[0]); y1 = max(y1, p[1]) } }
        val s = maxOf(x1 - x0, y1 - y0, minSize); val cx = (x0 + x1) / 2; val cy = (y0 + y1) / 2
        return strokes.map { st -> st.map { p -> doubleArrayOf((p[0] - cx) / s, (p[1] - cy) / s) } }
    }

    private fun sBox(ss: List<Stroke>): Box {
        var x0 = 1e9; var y0 = 1e9; var x1 = -1e9; var y1 = -1e9
        ss.forEach { st -> st.forEach { p -> if (p[0] < x0) x0 = p[0]; if (p[0] > x1) x1 = p[0]; if (p[1] < y0) y0 = p[1]; if (p[1] > y1) y1 = p[1] } }
        return Box((x0 + x1) / 2, (y0 + y1) / 2, maxOf(x1 - x0, y1 - y0, 0.06))
    }

    private fun sdist(a: Stroke, b: Stroke): Double { var s = 0.0; for (i in 0 until RN) s += hypot(a[i][0] - b[i][0], a[i][1] - b[i][1]); return s / RN }
    private fun srev(a: Stroke) = a.asReversed()
    private class Cost(val c: Double, val rev: Boolean)
    private fun scost(u: Stroke, t: Stroke): Cost { val f = sdist(u, t); val r = sdist(u, srev(t)) + REV_PEN; return if (f <= r) Cost(f, false) else Cost(r, true) }

    private class Merge(val m: Stroke, val pen: Double)
    /** 앞 획 끝과 뒤 획 시작이 가까울 때만 '이어 쓴 획'으로 인정 */
    private fun mergeOf(a: Stroke, b: Stroke): Merge? {
        val gap = hypot(b[0][0] - a[RN - 1][0], b[0][1] - a[RN - 1][1])
        return if (gap > MAX_GAP) null else Merge(resample(a + b), MERGE_PEN + gap * GAP_K)
    }

    /** 획순대로 맞추기 (이어 쓴 획·끊어 쓴 획·빠진 획 허용, 아직 덜 쓴 뒷획은 남은 획으로 따로 셈) */
    private fun alignDP(U: List<Stroke>, T: List<Stroke>): Double {
        val n = U.size; val m = T.size; val INF = 1e9
        val dp = Array(n + 1) { DoubleArray(m + 1) { INF } }
        val TM = arrayOfNulls<Merge>(max(0, m - 1)); for (j in 0 until m - 1) TM[j] = mergeOf(T[j], T[j + 1])
        val UM = arrayOfNulls<Merge>(max(0, n - 1)); for (i in 0 until n - 1) UM[i] = mergeOf(U[i], U[i + 1])
        dp[0][0] = 0.0
        for (i in 0..n) for (j in 0..m) {
            val v = dp[i][j]; if (v >= INF) continue
            if (i < n && j < m) dp[i + 1][j + 1] = min(dp[i + 1][j + 1], v + scost(U[i], T[j]).c)
            if (i < n && j + 1 < m) TM[j]?.let { dp[i + 1][j + 2] = min(dp[i + 1][j + 2], v + scost(U[i], it.m).c + it.pen) }
            if (i + 1 < n && j < m) UM[i]?.let { dp[i + 2][j + 1] = min(dp[i + 2][j + 1], v + scost(it.m, T[j]).c + it.pen) }
            if (i < n) dp[i + 1][j] = min(dp[i + 1][j], v + SKIP)
            if (j < m) dp[i][j + 1] = min(dp[i][j + 1], v + SKIP)
        }
        var best = INF; var bj = m
        for (j in 0..m) { val v = dp[n][j] + (m - j) * TAIL; if (v < best) { best = v; bj = j } }
        return if (n >= max(2, m - 2)) best / max(n, m) else dp[n][bj] / max(n, 1) + (m - bj) * REM_W
    }

    /** 헝가리안: a[쓴 획] = 정답 획 */
    private fun hungarian(C: Array<DoubleArray>): IntArray {
        val n = C.size
        val u = DoubleArray(n + 1); val v = DoubleArray(n + 1); val p = IntArray(n + 1); val way = IntArray(n + 1)
        for (i in 1..n) {
            p[0] = i; var j0 = 0
            val minv = DoubleArray(n + 1) { 1e9 }; val used = BooleanArray(n + 1)
            do {
                used[j0] = true; val i0 = p[j0]; var d = 1e9; var j1 = 0
                for (j in 1..n) if (!used[j]) {
                    val cur = C[i0 - 1][j - 1] - u[i0] - v[j]
                    if (cur < minv[j]) { minv[j] = cur; way[j] = j0 }
                    if (minv[j] < d) { d = minv[j]; j1 = j }
                }
                for (j in 0..n) { if (used[j]) { u[p[j]] += d; v[j] -= d } else minv[j] -= d }
                j0 = j1
            } while (p[j0] != 0)
            do { val j1 = way[j0]; p[j0] = p[j1]; j0 = j1 } while (j0 != 0)
        }
        val a = IntArray(n); for (j in 1..n) a[p[j] - 1] = j - 1
        return a
    }

    private class Free(val cost: Double, val assign: IntArray, val inv: Int)
    /** 획 수가 같을 때: 순서 무시하고 가장 잘 맞는 짝 (획순 틀린 글씨도 인식) */
    private fun alignFree(U: List<Stroke>, T: List<Stroke>): Free {
        val n = U.size
        val C = Array(n) { i -> DoubleArray(T.size) { j -> scost(U[i], T[j]).c } }
        val a = hungarian(C)
        var cost = 0.0; var inv = 0
        for (i in 0 until n) { cost += C[i][a[i]]; for (k in i + 1 until n) if (a[k] < a[i]) inv++ }
        return Free(cost + inv * ORDER_PEN, a, inv)
    }

    private fun prepUser(strokes: List<Stroke>): Prep { val R = strokes.map { resample(it) }; return Prep(R, sBox(R), fitBox(R, 0.12)) }

    private class Moved(val U: List<Stroke>, val pen: Double)
    /** 정답 앞 k획의 상자에 맞춰 옮기고 늘림 + 많이 옮길수록 조금 감점 */
    private fun boxTo(P: Prep, T: Tpl, k: Int): Moved {
        val bt = T.pre[k - 1]; val bu = P.box
        val full = k >= T.abs.size
        val sc = max(if (full) 1 / BOX_SC_MAX else 0.6, min(if (full) BOX_SC_MAX else 1.6, bt.s / bu.s))
        val U = P.abs.map { st -> st.map { p -> doubleArrayOf((p[0] - bu.cx) * sc + bt.cx, (p[1] - bu.cy) * sc + bt.cy) } }
        val part = k < T.abs.size
        val kp = if (part) BOX_PART_K else 0.04; val ks = if (part) BOX_PART_S else 0.02
        return Moved(U, kp * hypot(bt.cx - bu.cx, bt.cy - bu.cy) + ks * abs(ln(sc)))
    }

    private fun matchChar(P: Prep, c: String): Double {
        val T = tpl[c] ?: return 9.0
        val n = P.abs.size; val m = T.abs.size
        val B = boxTo(P, T, min(n, m))
        var best = min(alignDP(P.abs, T.abs), alignDP(B.U, T.abs) + B.pen)
        if (n < m && n >= m - 2) { val F = boxTo(P, T, m); best = min(best, alignDP(F.U, T.abs) + F.pen) }
        if (n == m) best = minOf(best, alignFree(P.abs, T.abs).cost / n, alignFree(B.U, T.abs).cost / n + B.pen)
        return best
    }

    /** 후보 list 안에서 쓴 글씨와 가까운 순서 (웹 recognizeIn) */
    fun recognizeIn(strokes: List<Stroke>, list: Collection<String>, k: Int = 20): List<Cand> {
        if (strokes.isEmpty()) return emptyList()
        val P = prepUser(strokes); val n = P.abs.size
        class R(val c: String, var d: Double, val m: Int)
        val rs = list.filter { c -> tpl[c]?.let { it.abs.size >= n - 2 } == true }.map { R(it, matchChar(P, it), tpl[it]!!.abs.size) }
        // 쓴 획수 그대로 '다 쓴' 글자가 잘 맞으면, 아직 덜 쓴 글자보다 앞에 둠
        val bc = rs.filter { it.m == n }.minOfOrNull { it.d }?.let { min(it, 9.0) } ?: 9.0
        if (bc <= CMP_T) rs.forEach { if (it.m > n) it.d += CMP_X }
        return rs.sortedBy { it.d }.take(k).map { Cand(it.c, it.d) }
    }

    // ── 써 보기 채점 ─────────────────────────────────────────
    /** 정답 글자 c를 옛 방식(획 비교)으로 맞게 썼나 (웹 writeMode 의 judge) */
    fun judgeOld(strokes: List<Stroke>, c: String, owned: Collection<String>): Boolean {
        val L = LinkedHashSet(owned).apply { add(c) }
        val r = recognizeIn(strokes, L, 5)
        if (r.isEmpty()) return false
        if (r[0].c == c) return true
        val i = r.indexOfFirst { it.c == c }
        return strokes.size == strokes(c) && i in 0..2 && r[i].d < 0.12
    }

    /** 두 부품 글자를 부품 자리만 바꿔 썼는지 (明 → 月日). 아니면 null */
    fun partSwap(strokes: List<Stroke>, c: String): String? {
        val x = data[c] ?: return null
        val cp = x.p; val ps = x.pos
        if (x.base || cp == null || ps == null || cp.size != 2 || ps.size < 2) return null
        val a = cp[0]; val b = cp[1]
        if (a == b || !tpl.containsKey(a) || !tpl.containsKey(b)) return null
        val na = tpl[a]!!.abs.size; val nb = tpl[b]!!.abs.size
        if (na + nb != strokes.size) return null
        val ax = if (ps[0] == "L" && ps[1] == "R") 0 else if (ps[0] == "T" && ps[1] == "B") 1 else return null
        fun d(st: List<Stroke>, ch: String) = matchChar(prepUser(st), ch)
        fun cen(st: List<Stroke>): Double { val q = sBox(st.map { resample(it) }); return if (ax == 1) q.cy else q.cx }
        class Opt(val A: List<Stroke>, val B: List<Stroke>, val c: Double, val m: Double, var alt: Double? = null)
        var best: Opt? = null
        for (k in linkedSetOf(na, nb)) {
            val s1 = strokes.subList(0, k); val s2 = strokes.subList(k, strokes.size)
            val opts = ArrayList<Opt>()
            if (k == na) { val p = d(s1, a); val q = d(s2, b); opts.add(Opt(s1, s2, p + q, max(p, q))) }
            if (k == nb) { val p = d(s1, b); val q = d(s2, a); opts.add(Opt(s2, s1, p + q, max(p, q))) }
            for (o in opts) {
                val bb = best
                if (bb == null || o.c < bb.c) {
                    if (bb != null) bb.alt = min(bb.alt ?: 9.0, bb.c)
                    o.alt = if (bb != null) min(bb.alt ?: 9.0, bb.c) else 9.0
                    best = o
                } else bb.alt = min(bb.alt ?: 9.0, o.c)
            }
        }
        val bb = best ?: return null
        if (bb.m > 0.1 || (bb.alt ?: 9.0) - bb.c < 0.03) return null   // 두 덩어리가 각각 부품 모양과 잘 맞고, 어느 쪽인지 분명할 때만
        if (cen(bb.B) - cen(bb.A) > -0.08) return null                // a 모양이 b 모양보다 앞(왼쪽/위)에 있으면 정상
        val w = if (ax == 1) "위" to "아래" else "왼쪽" to "오른쪽"
        return "부품 자리가 바뀌었어요 · $a ${w.first}, $b ${w.second}"
    }

    /** 채점 결과: kind = ok(맞음) · order(모양은 맞고 획순·방향이 틀림) · shape(모양이 다름) */
    data class Diag(val kind: String, val msgs: List<String>)

    /**
     * 써 보기 채점 (웹 diagWrite). recOk = 글자 판정(ML Kit 또는 옛 방식)이 맞다고 했나,
     * ml = ML Kit 후보(있으면), mlNo = ML Kit 이 '아님'이라고 판정함 → 모양은 기준값과 상관없이 틀림
     */
    fun diagWrite(strokes: List<Stroke>, c: String, recOk: Boolean, ml: List<String>?, mlNo: Boolean, owned: Collection<String>): Diag {
        val T = tpl[c] ?: return Diag(if (recOk) "ok" else "shape", emptyList())
        val P = prepUser(strokes); val n = P.abs.size; val m = T.abs.size
        if (n != m) return Diag("shape", listOf(if (n < m) "획이 ${m - n}개 모자라요" else "획이 ${n - m}개 많아요"))
        partSwap(strokes, c)?.let { return Diag("shape", listOf(it)) }
        val A = alignFree(P.fit, T.fit); val B = alignFree(P.abs, T.abs)
        val useA = A.cost <= B.cost; val R = if (useA) A else B; val U = if (useA) P.fit else P.abs; val TT = if (useA) T.fit else T.abs
        class Per(val j: Int, val d: Double, val rev: Boolean)
        val per = R.assign.mapIndexed { i, j -> val f = sdist(U[i], TT[j]); val r = sdist(U[i], srev(TT[j])); Per(j, min(f, r), f - r > DG_REV) }
        val avg = per.sumOf { it.d } / n; val mx = per.maxOf { it.d }
        if (!recOk && (mlNo || avg > DG_AVG || mx > DG_MAX)) {
            val bad = per.filter { it.d > DG_BAD }.sortedByDescending { it.d }.take(3).map { it.j + 1 }.sorted()
            val msgs = ArrayList<String>()
            if (bad.isNotEmpty()) msgs += "${bad.joinToString("·")}번 획의 모양이나 위치가 달라요"
            if (!ml.isNullOrEmpty()) { if (ml[0] != c) msgs += "${ml[0]}처럼 보여요" }
            else {
                val top = recognizeIn(strokes, LinkedHashSet(owned).apply { add(c) }, 1).firstOrNull()
                if (top != null && top.c != c && top.d < 0.1) msgs += "${top.c}처럼 보여요"
            }
            if (msgs.isEmpty()) msgs += "전체 모양이 정답과 달라요"
            return Diag("shape", msgs)
        }
        val msgs = ArrayList<String>()
        val k = R.assign.withIndex().indexOfFirst { (i, j) -> j != i }
        if (k >= 0) msgs += "${k + 1}번 획 차례에 ${R.assign[k] + 1}번 획을 먼저 썼어요"
        val rv = per.filter { it.rev }.map { it.j + 1 }.sorted()
        if (rv.isNotEmpty()) msgs += "${rv.take(3).joinToString("·")}번 획을 반대 방향으로 그었어요"
        return Diag(if (msgs.isEmpty()) "ok" else "order", msgs)
    }

    /** 한자 쓰기 칸 아래 짧은 피드백 (웹 strokeFeedback): 획순·방향만 */
    fun strokeFeedback(strokes: List<Stroke>, c: String): String {
        val T = tpl[c] ?: return ""
        if (T.abs.size != strokes.size) return ""
        val P = prepUser(strokes)
        val A = alignFree(P.fit, T.fit); val B = alignFree(P.abs, T.abs)
        val useA = A.cost <= B.cost; val R = if (useA) A else B; val U = if (useA) P.fit else P.abs; val TT = if (useA) T.fit else T.abs
        val rev = ArrayList<Int>()
        R.assign.forEachIndexed { i, j -> if (scost(U[i], TT[j]).rev) rev.add(j + 1) }
        val msgs = ArrayList<String>()
        if (R.inv > 0) msgs += "획순이 조금 달라요"
        if (rev.isNotEmpty()) msgs += "${rev.take(3).joinToString("·")}번째 획 방향이 반대예요"
        return msgs.joinToString(" · ")
    }

    /** ML Kit 후보로 본 '정답 c를 맞게 썼나': 1위면 맞음 · 3위 안이면 획수가 맞고 앞 순위에 헷갈리는 짝이 없을 때만 */
    fun mlRankOk(ml: List<String>, c: String, n: Int): Boolean {
        val i = ml.indexOf(c)
        if (i == 0) return true
        if (i < 0 || i > 2 || n != strokes(c)) return false
        return ml.subList(0, i).none { it in (LOOK[c] ?: emptyList()) }
    }

    /** ML Kit 이 모르는 글자를 옛 방식으로 판정할 때 막는 경우: ML Kit 1위가 훨씬 단순한 글자 */
    fun mlSimpler(ml: List<String>, c: String) = ml.isNotEmpty() && ml[0] != c && strokes(ml[0]) < strokes(c) - 1

    data class Judge(val ok: Boolean, val by: String, val ml: List<String>?)

    /** 정답 글자가 정해진 채점 (웹 inkJudge). ml = ML Kit 후보(못 쓰면 null) */
    fun judge(strokes: List<Stroke>, c: String, ml: List<String>?, owned: Collection<String>): Judge {
        if (ml != null) {
            if (mlRankOk(ml, c, strokes.size)) return Judge(true, "ml", ml)
            if (c !in MLK_WEAK || mlSimpler(ml, c)) return Judge(false, "ml", ml)
        }
        return Judge(judgeOld(strokes, c, owned), "old", ml)
    }

    companion object {
        const val RN = 16
        private const val REV_PEN = 0.07; private const val MERGE_PEN = 0.05; private const val SKIP = 0.32; private const val TAIL = 0.14
        private const val ORDER_PEN = 0.025; private const val MAX_GAP = 0.6; private const val GAP_K = 0.35
        private const val REM_W = 0.012; private const val BOX_PART_K = 0.12; private const val BOX_PART_S = 0.05
        private const val CMP_T = 0.06; private const val CMP_X = 0.03; private const val BOX_SC_MAX = 2.4
        private const val DG_AVG = 0.085; private const val DG_MAX = 0.16; private const val DG_BAD = 0.13; private const val DG_REV = 0.05

        /** 헷갈리는 짝 (웹 LOOK) */
        val LOOK = mapOf("土" to listOf("士"), "士" to listOf("土"), "八" to listOf("儿"), "儿" to listOf("八"), "日" to listOf("冃"), "冃" to listOf("日"))

        /** ML Kit 이 모를 수 있는 글자: 상용한자가 아닌 부품·부수와 비상용 글자 (웹 MLK_WEAK) */
        val MLK_WEAK: Set<String> = ("艹儿冃丶宀攵頁⻌彳阝气广厂豕襾叚夂亥卩丨冂开厶尸聿廴僉鬲夬匕丿奚丂囗瓜隹壴咼匸勹乀冖帚丩艮菫其爰而辰彑弋疒癶滕卯虍亦鼠彔侖龍尞娄坴夌离粦莫毋豸勿宓菐咅辟并甫畐复夆奞弗夋乍彡爿冋巽埶尭疋攸叟尗巛桼卬厓翟襄屰或寅昷甬袁韋幺兪茲匚氐啇亅也冫凵冘乇敝劦蒦乎隺奐睘匃舛禸焚昌沐圭杏李焱吠亘从佰兀兌关吾坐妾孟帛庄朋歹沓羔肋胡朮吅哭喿澡哥禾殳曷咸廿弘隶冓盍亢桀圣竟苟戈廾卦扣亠喬乂尹躬几匀无屮洛酉栗弯曼肓罔苜戍皃戊尃卜溥髟釆潘屏逢孚卉賁巴它吊胥夭朔馭孰戠勺昜彖云敖于禺戉戌酋愈閏壬朿此咨戔冉戎敕仔隼之窄楚允尤荅彭扁赫縣夾昏芒董匈呑")
            .codePoints().toArray().map { String(Character.toChars(it)) }.toSet()
    }
}
