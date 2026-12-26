package com.hanjamerge.app.game

import com.hanjamerge.app.data.HanjaData
import com.hanjamerge.app.ink.InkMatch
import com.hanjamerge.app.ink.Stroke
import kotlin.math.abs

/**
 * 한자 쓰기(도면) 판정 — 웹 openWriter 의 judge·judgeOld·confident·order·groups·lockScan 을 그대로 옮김.
 * 무슨 글자인가 = ML Kit 후보(mlRes, 없으면 획 비교) · '잘 썼어요'(초록 도면) = 획수가 같고 모양이 맞을 때
 */
class WriterLogic(private val d: HanjaData, private val m: InkMatch) {
    fun strokes(c: String) = m.strokes(c)

    /** 추천을 믿을 만한가: 충분히 썼거나, 1등이 2등보다 확실히 나을 때 */
    fun confident(res: List<InkMatch.Cand>, n: Int): Boolean {
        val top = res.firstOrNull() ?: return false
        if (top.d > 0.15) return false
        val need = strokes(top.c).takeIf { it > 0 } ?: 3
        return n >= minOf(3, need) || (if (res.size > 1) res[1].d - top.d > 0.035 else true)
    }

    /** 한 번 쓸 때마다 계산한 것 (웹 update 앞부분) */
    class Read(val allRes: List<InkMatch.Cand>, val lastRes: List<InkMatch.Cand>)

    fun read(st: List<Stroke>, owned: List<String>, guide: String?): Read {
        if (guide != null || st.isEmpty()) return Read(emptyList(), emptyList())
        val all = m.recognizeIn(st, owned, 30)
        val last = if (all.size < 5) m.recognizeIn(st, owned) else all
        return Read(all, last)
    }

    /** 옛 방식 판정 (웹 judgeOld) */
    fun judgeOld(st: List<Stroke>, guide: String?, r: Read, lockTop: String?, owned: List<String>): String? {
        if (st.isEmpty()) return null
        if (guide != null) {
            val t = m.recognizeIn(st, owned).firstOrNull()
            return if (st.size == strokes(guide) && t != null && t.c == guide && t.d <= OK_D + 0.02) guide else null
        }
        val t = r.lastRes.firstOrNull() ?: return null
        if (lockTop != null) return null
        if (st.size != strokes(t.c) || t.d > OK_D) return null
        if (r.lastRes.size > 1 && r.lastRes[1].d - t.d < OK_GAP) return null
        return t.c
    }

    /** 잘 쓴 글씨(초록 도면) 판정 (웹 judge) */
    fun judge(st: List<Stroke>, guide: String?, ml: List<String>?, r: Read, lockTop: String?, owned: List<String>): String? {
        if (st.isEmpty()) return null
        val n = st.size
        if (ml != null) {
            if (guide != null) {
                if (n != strokes(guide)) return null
                if (m.mlRankOk(ml, guide, n)) return guide
                return if (guide in InkMatch.MLK_WEAK && !m.mlSimpler(ml, guide) && judgeOld(st, guide, r, lockTop, owned) == guide) guide else null
            }
            val t = ml.firstOrNull()
            if (t != null && t in owned && n == strokes(t)) return t
            val o = judgeOld(st, guide, r, lockTop, owned)
            return if (o != null && o in InkMatch.MLK_WEAK && o !in ml && !m.mlSimpler(ml, o)) o else null
        }
        return judgeOld(st, guide, r, lockTop, owned)
    }

    /** 아무것도 안 썼을 때 도면 순서: 단계 순서, 같은 단계면 기본 카드 먼저 */
    fun baseOrder(owned: List<String>): List<String> =
        owned.sortedWith(compareBy({ d[it]?.stage ?: 99 }, { if (d[it]?.base == true) 0 else 1 }))

    /** 도면 목록 순서 (웹 order): 도면을 깔았으면 그것 먼저 · 쓰면 비슷한 순서 */
    fun order(st: List<Stroke>, guide: String?, ml: List<String>?, r: Read, lockSet: Set<String>, owned: List<String>): List<String> {
        if (guide != null) return listOf(guide) + baseOrder(owned).filter { it != guide }
        if (st.isEmpty()) return baseOrder(owned)
        val own = owned.toHashSet(); val n = st.size
        val top = if (ml != null) ml.filter { it in own } + r.allRes.map { it.c }.filter { it in own && it !in ml }
        else r.allRes.filter { it.c in own || it.c in lockSet }.map { it.c }
        val topSet = top.toHashSet()
        val rest = baseOrder(owned).filter { it !in topSet }.sortedBy { abs(strokes(it) - n) }
        return top + rest
    }

    /** 칸이 비었을 때 도면 묶음: 부수별 · 획수 · 최근 */
    class Group(val key: String, val head: String?, val r: String?, val v: String?, val items: List<String>)

    fun groups(sort: String, owned: List<String>): List<Group> {
        val idx = owned.withIndex().associate { it.value to it.index }
        val byStage = compareBy<String>({ d[it]?.stage ?: 99 }, { idx[it] ?: 0 })
        if (sort == "new") return listOf(Group("new", null, null, null, owned.asReversed()))
        if (sort == "str") {
            val G = LinkedHashMap<Int, MutableList<String>>()
            owned.forEach { G.getOrPut(strokes(it)) { mutableListOf() }.add(it) }
            return G.entries.sortedBy { it.key }.map { (n, L) -> Group("s$n", "${n}획", null, null, L.sortedWith(byStage)) }
        }
        val G = LinkedHashMap<String, MutableList<String>>()
        owned.forEach { c -> G.getOrPut(d[c]?.rad?.ifEmpty { c } ?: c) { mutableListOf() }.add(c) }
        return G.entries.sortedWith(compareBy({ d[it.key]?.stage ?: 99 }, { d.order[it.key] ?: -1 })).map { (r, L) ->
            val v = L.mapNotNull { d[it]?.v }.firstOrNull { it[0] == r }?.getOrNull(1)
            Group("r$r", d[r]?.ko ?: "", r, v, L.sortedWith(compareBy<String> { if (it == r) 0 else 1 }.then(byStage)))
        }
    }

    /**
     * 아직 없는 한자로 '확실히' 인식될 때만 🔒 안내 (웹 lockScan): 획수가 ±1인 안 가진 글자 중
     * 1등이 충분히 잘 맞고 2등과 차이가 클 때. 무거우니 쓰는 손을 멈춘 뒤 백그라운드에서
     */
    fun lockScan(st: List<Stroke>, r: Read, owned: Set<String>): String? {
        val n = st.size
        val L = m.chars.filter { it !in owned && abs(strokes(it) - n) <= 1 }
        val R = ArrayList<InkMatch.Cand>()
        L.chunked(24).forEach { R += m.recognizeIn(st, it, 24) }   // 웹처럼 24자씩 (덜 쓴 글자 보정도 묶음마다)
        val all = (R + r.allRes).sortedBy { it.d }
        val t = all.firstOrNull() ?: return null
        return if (t.c !in owned && t.d <= OK_D && abs(strokes(t.c) - n) <= 1 && (all.size < 2 || all[1].d - t.d >= 0.02)) t.c else null
    }

    companion object {
        /** '잘 쓴 글씨' 기준: 점수 0.085 이하 + 2등과 차이 */
        const val OK_D = 0.085
        const val OK_GAP = 0.012
    }
}
