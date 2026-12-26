package com.hanjamerge.app.srs

import java.time.Instant
import java.time.ZoneId
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 간격 반복 (Anki 방식) — 웹 game.js 의 sr* 함수를 그대로 옮김.
 * 글자마다 공부 방식별 카드: f = 뜻·읽기 맞히기, w = 손으로 쓰기(3단계)
 *
 * q 상태(0 새 · 1 학습 중 · 2 복습 · 3 다시 익히는 중) · s 학습 단계 · e 쉬움 계수 · i 복습 간격(일)
 * d 다음에 나올 시각 · l 잊은 횟수 · n 답한 횟수 · t 마지막으로 본 시각 · li 잊었을 때 돌아갈 간격
 */
data class SrsCard(
    val q: Int = 0,
    val s: Int = 0,
    val e: Double = 2.5,
    val i: Int = 0,
    val d: Long = 0,
    val l: Int = 0,
    val n: Int = 0,
    val t: Long = 0,
    val li: Int? = null,
)

/** 오늘 볼 카드 묶음: 새 글자(하루 제한까지) · 학습 중(20분 안) · 복습할 때가 된 글자 */
data class Pools(val nw: List<String>, val lrn: List<String>, val rev: List<String>) {
    val total get() = nw.size + lrn.size + rev.size
}

/** 다음 카드: k = n 새 · l 학습 · r 복습 */
data class Pick(val c: String?, val k: Char?, val pools: Pools)

object Srs {
    const val MIN = 60_000L
    const val DAY = 86_400_000L
    private val LEARN = listOf(1.0, 10.0)   // 학습 단계(분)
    private val RELEARN = listOf(10.0)      // 다시 익히기(분)
    const val AHEAD = 20                     // 볼 카드가 없으면 20분 안에 나올 학습 카드를 당겨서
    const val NEW_DAY = 20                   // 하루 새 글자 기본 20자
    val GRADES = listOf(1 to "다시", 2 to "어려움", 3 to "괜찮음", 4 to "쉬움")

    /** 테스트에서 시간대를 고정할 수 있게 */
    var zone: ZoneId = ZoneId.systemDefault()

    /** 하루는 새벽 4시에 바뀜 (Anki와 같음): t 가 속한 '하루'의 시작(그날 04:00) */
    fun day(t: Long): Long {
        val date = Instant.ofEpochMilli(t - 4 * 3_600_000L).atZone(zone).toLocalDate()
        return date.atTime(4, 0).atZone(zone).toInstant().toEpochMilli()
    }

    /** JS Math.round 와 같게 (0.5 는 올림) */
    private fun jsRound(x: Double): Long = Math.round(x)

    /** g: 1 다시 · 2 어려움 · 3 괜찮음 · 4 쉬움 */
    fun next(o0: SrsCard?, g: Int, now: Long): SrsCard {
        var q = o0?.q ?: 0
        var s = o0?.s ?: 0
        var e = o0?.e ?: 2.5
        var i = o0?.i ?: 0
        var d = o0?.d ?: 0L
        var l = o0?.l ?: 0
        var li = o0?.li
        fun mins(k: Double) { d = now + (k * MIN).toLong() }
        fun grad(x: Double) {
            q = 2; s = 0
            i = min(max(1L, jsRound(x)), 3650L).toInt()
            d = day(now) + i * DAY
        }
        if (q == 2) {   // 복습 카드
            when (g) {
                1 -> { l++; e = max(1.3, e - .2); q = 3; s = 0; li = 1; mins(RELEARN[0]) }   // 잊음 → 10분 뒤에 다시 익히기
                2 -> { e = max(1.3, e - .15); grad(max(i + 1.0, i * 1.2)) }
                3 -> grad(max(i + 1.0, i * e))
                else -> { grad(max((jsRound(max(i + 1.0, i * e)) + 1).toDouble(), i * e * 1.3)); e += .15 }   // 쉬움은 괜찮음보다 항상 길게
            }
        } else {   // 새 카드 · 학습 중 · 다시 익히는 중 → 분 단위 단계(1분 → 10분)를 지나면 하루 간격으로 졸업
            val L = if (q == 3) RELEARN else LEARN
            if (q == 0) q = 1
            when (g) {
                1 -> { s = 0; mins(L[0]) }
                2 -> mins(if (s == 0 && L.size > 1) (L[0] + L[1]) / 2 else L[s])
                3 -> if (s + 1 < L.size) { s++; mins(L[s]) } else grad(if (q == 3) (li ?: 1).toDouble() else 1.0)
                else -> grad(if (q == 3) ((li ?: 1) + 1).toDouble() else 4.0)
            }
        }
        return SrsCard(q = q, s = s, e = e, i = i, d = d, l = l, n = (o0?.n ?: 0) + 1, t = now, li = li)
    }

    /** 아직 복습할 때가 아닌 글자(연습)는 맞혀도 일정 그대로 · 틀리면 다시 익히기에 넣음. null = 바꾸지 않음 */
    fun grade(o: SrsCard?, g: Int, now: Long): SrsCard? =
        if (o != null && o.q == 2 && o.d > now && g > 1) null else next(o, g, now)

    /** 하루 새 글자 수 (newDay: null = 기본 20, 0 = 제한 없음) */
    fun limit(newDay: Int?): Int = when (newDay) { null -> NEW_DAY; 0 -> Int.MAX_VALUE; else -> newDay }

    /** 기억 세기: 학습 중·다시 익히는 중 < 0 · 처음 보는 글자 = null · 외운 글자 = 간격 × 쉬움 × 지금 기억하고 있을 확률(간격만큼 지나면 90%) */
    fun pow(o: SrsCard?, now: Long): Double? {
        if (o == null || o.q == 0) return null
        if (o.q != 2) return -1.0 - o.l
        return o.i * o.e / 2.5 * .9.pow(max(0.0, (now - o.t).toDouble() / DAY) / max(1, o.i))
    }

    /** 공부 방식들 중 가장 약한 쪽 (기록이 없으면 0) */
    fun know(cards: List<SrsCard?>, now: Long): Double = cards.mapNotNull { pow(it, now) }.minOrNull() ?: 0.0

    fun pools(cs: List<String>, card: (String) -> SrsCard?, newDay: Int?, newUsed: Int, now: Long): Pools {
        val nw = ArrayList<String>(); val lrn = ArrayList<String>(); val rev = ArrayList<String>()
        for (c in cs) {
            val o = card(c)
            if (o == null || o.q == 0) nw.add(c)
            else if (o.q == 2) { if (o.d <= now) rev.add(c) }
            else if (o.d <= now + AHEAD * MIN) lrn.add(c)
        }
        val revS = rev.sortedBy { pow(card(it), now) ?: 0.0 }
        val lrnS = lrn.sortedBy { card(it)!!.d }
        val take = max(0L, limit(newDay).toLong() - newUsed).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        return Pools(nw.take(take), lrnS, revS)
    }

    /** 때가 된 학습 카드 → 복습·새 글자(섞어서) → 곧 나올 학습 카드 당겨서 */
    fun pick(P: Pools, card: (String) -> SrsCard?, now: Long, rnd: () -> Double = Math::random): Pick {
        val ln = P.lrn.firstOrNull { card(it)!!.d <= now }
        if (ln != null) return Pick(ln, 'l', P)
        if (P.rev.isNotEmpty() || P.nw.isNotEmpty()) {
            val nw = P.nw.isNotEmpty() && (P.rev.isEmpty() || rnd() < P.nw.size.toDouble() / (P.nw.size + P.rev.size))
            return if (nw) Pick(P.nw[0], 'n', P) else Pick(P.rev[0], 'r', P)
        }
        return if (P.lrn.isNotEmpty()) Pick(P.lrn[0], 'l', P) else Pick(null, null, P)
    }

    /** "3일" · "1.5달" · "2년" */
    fun span(k: Int): String = when {
        k < 30 -> "${k}일"
        k < 365 -> "${num1(k / 30.0)}달"
        else -> "${num1(k / 365.0)}년"
    }

    /** JS +(x.toFixed(1)) 처럼: 소수 첫째 자리, .0 이면 정수 */
    private fun num1(x: Double): String {
        val r = Math.round(x * 10) / 10.0
        return if (r == Math.floor(r)) r.toLong().toString() else r.toString()
    }

    /** "5분 뒤" · "오늘" · "내일" · "모레" · "3일 뒤" */
    fun whenText(t: Long, now: Long): String {
        if (t - now < 3_600_000L) return "${max(1, ceil((t - now).toDouble() / MIN).toInt())}분 뒤"
        val k = Math.round((day(t) - day(now)).toDouble() / DAY).toInt()
        return when { k <= 0 -> "오늘"; k == 1 -> "내일"; k == 2 -> "모레"; else -> "${span(k)} 뒤" }
    }

    /** 버튼 위 간격 미리보기 */
    fun ivText(o: SrsCard?, g: Int, now: Long): String {
        if (o != null && o.q == 2 && o.d > now && g > 1) return "그대로"
        val x = next(o, g, now)
        return if (x.q == 2) span(x.i) else "<${ceil((x.d - now).toDouble() / MIN).toInt()}분"
    }

    /** 다 봤을 때 아래 안내 줄들 */
    fun info(cs: List<String>, card: (String) -> SrsCard?, newDay: Int?, now: Long): List<String> {
        val os = cs.mapNotNull { card(it) }.filter { it.q != 0 }
        val out = ArrayList<String>()
        val lr = os.filter { it.q != 2 }
        if (lr.isNotEmpty()) out += "익히는 중 ${lr.size}자 · ${whenText(lr.minOf { it.d }, now)}"
        val rv = os.filter { it.q == 2 && it.d > now }.map { day(it.d) }
        if (rv.isNotEmpty()) { val t = rv.min(); out += "다음 복습 · ${whenText(t, now)} ${rv.count { it == t }}자" }
        val nw = cs.size - os.size
        if (nw > 0) out += "남은 새 글자 ${nw}자 · 하루 ${if (limit(newDay) == Int.MAX_VALUE) "제한 없음" else "${limit(newDay)}자씩"}"
        return out
    }

    /** 목록 카드의 꼬리표 */
    enum class Tag { NEW, AGAIN, LEARN, DUE, NONE }

    /** 꼬리표 + 기억 막대(0~1, 색 단계: 0 다시 익힘 빨강 · 1 약함 주황 · 2 보통 노랑 · 3 튼튼 초록), 처음 보는 글자는 막대 없음 */
    data class TagInfo(val tag: Tag, val bar: Float?, val level: Int)

    fun tag(cards: List<SrsCard?>, now: Long): TagInfo {
        val os = cards.filterNotNull().filter { it.q != 0 }
        if (os.isEmpty()) return TagInfo(Tag.NEW, null, 0)
        val k = know(cards, now)
        val p = max(.06, min(1.0, ln(1 + max(0.0, k)) / ln(91.0))).toFloat()
        val lv = if (k < 0) 0 else if (k >= 21) 3 else if (k >= 4) 2 else 1
        val t = when {
            os.any { it.q == 3 } -> Tag.AGAIN
            os.any { it.q == 1 } -> Tag.LEARN
            os.any { it.d <= now } -> Tag.DUE
            else -> Tag.NONE
        }
        return TagInfo(t, p, lv)
    }

    /** 학습률: 맞히기 4단계(모름·어려움·쉬움·완전쉬움) 수와 %, 써 보기는 복습 단계인 글자 수 */
    data class Stat(val levels: IntArray, val flipPct: Int, val writeKnown: Int, val writePct: Int, val total: Int)

    fun stat(cs: List<String>, f: (String) -> SrsCard?, w: (String) -> SrsCard?): Stat {
        val n = cs.size
        val k = IntArray(4)
        cs.forEach { c -> val o = f(c); k[if (o == null || o.q != 2) 0 else if (o.i < 7) 1 else if (o.i < 21) 2 else 3]++ }
        val fr = if (n == 0) 0 else Math.round((k[1] + k[2] * 2 + k[3] * 3) / (3.0 * n) * 100).toInt()
        val kw = cs.count { w(it)?.q == 2 }
        return Stat(k, fr, kw, if (n == 0) 0 else Math.round(kw * 100.0 / n).toInt(), n)
    }

    fun pct(v: Int, n: Int) = if (n == 0) 0 else Math.round(v * 100.0 / n).toInt()
}
