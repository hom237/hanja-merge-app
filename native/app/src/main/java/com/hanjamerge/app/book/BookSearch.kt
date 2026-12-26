package com.hanjamerge.app.book

import com.hanjamerge.app.data.HanjaData

/**
 * 도감 검색 — 웹 game.js 의 bookIdx·bookSearch·renderBookRes 정렬을 그대로 옮김.
 * 한자(木 → 그 글자 + 그 글자가 들어가는 합성 한자) / 초성(ㄴㅁ) / 한국어 훈음(나무·목·나무목) / 가나(き·キ·もく)
 */
class BookSearch(private val data: HanjaData) {

    enum class Mode { HANJA, KO, KANA, NONE }

    data class Result(
        val mode: Mode,
        val main: List<String>,   // 점수 < 5
        val sub: List<String>,    // 점수 5: 찾은 한자가 들어가는 합성 한자
        val hz: List<String>,     // 한자로 찾았을 때 찾은 한자들
    ) {
        val size get() = main.size + sub.size
    }

    private class Idx(val hun: String, val eum: String, val ko: String, val cho: String, val full: List<String>, val stem: List<String>)

    private val idx: Map<String, Idx> by lazy {
        data.chars.associate { x ->
            val ko = (x.hun + x.eum).replace(WS, "")
            val rd = (x.on.split('・') + x.kun.split('・')).filter { it.isNotEmpty() }.map(::toHira)
            x.c to Idx(
                hun = x.hun.replace(WS, ""), eum = x.eum, ko = ko, cho = choOf(ko),
                full = rd.map { it.replace(".", "") }, stem = rd.map { it.substringBefore('.') },
            )
        }
    }

    /** 빈 검색어면 null (전체 도감을 보여 줌) */
    fun search(raw: String, owned: (String) -> Boolean = { true }): Result? {
        val q = raw.replace(WS, "")
            .replace(Regex("[辶辵]"), "⻌").replace(Regex("[⻖⻏]"), "阝").replace("艸", "艹").replace("攴", "攵")
        if (q.isEmpty()) return null
        val hits = LinkedHashMap<String, Int>()
        fun put(c: String, sc: Int) { val o = hits[c]; if (o == null || o > sc) hits[c] = sc }

        val hz = codePoints(q).filter { data.byC.containsKey(it) }
        val mode: Mode
        if (hz.isNotEmpty()) {
            hz.forEach { h -> put(h, 0); data.comps.forEach { x -> if (x.p!!.contains(h)) put(x.c, 5) } }
            mode = Mode.HANJA
        } else if (q.all { it in 'ㄱ'..'ㅎ' }) {
            for ((c, k) in idx) when {
                k.cho == q -> put(c, 0)
                k.cho.startsWith(q) -> put(c, 2)
                k.cho.contains(q) -> put(c, 3)
            }
            mode = Mode.KO
        } else if (q.any { it in '가'..'힣' }) {
            for ((c, k) in idx) when {
                k.ko == q -> put(c, 0)
                k.hun == q || k.eum == q -> put(c, 1)
                k.hun.startsWith(q) || k.ko.startsWith(q) -> put(c, 2)
                k.ko.contains(q) -> put(c, 3)
            }
            mode = Mode.KO
        } else {
            val kq = toHira(q)
            if (kq.all { it in '\u3040'..'\u309f' || it == 'ー' }) {
                for ((c, k) in idx) {
                    if (k.full.contains(kq) || k.stem.contains(kq)) put(c, 0)
                    else if (kq.length > 1 && k.full.any { it.startsWith(kq) }) put(c, 2)   // 한 글자(き)는 딱 맞는 읽기만
                }
                mode = Mode.KANA
            } else mode = Mode.NONE
        }
        // 정렬: 점수 → 가진 글자 먼저 → 단계 → 도감 순서
        val sorted = hits.keys.sortedWith(
            compareBy<String>({ hits[it] }, { if (owned(it)) 0 else 1 }, { data[it]?.stage ?: 99 }, { data.order[it] ?: Int.MAX_VALUE })
        )
        return Result(mode, sorted.filter { hits[it]!! < 5 }, sorted.filter { hits[it]!! >= 5 }, hz)
    }

    /** "木이 들어가는 합성 한자" / "木·火 중 하나가 들어가는 합성 한자" */
    fun subTitle(r: Result): String {
        if (r.hz.size > 1) return r.hz.joinToString("·") + " 중 하나가 들어가는 합성 한자"
        val h = r.hz.first()
        val e = data[h]?.eum.orEmpty()
        val k = if (e.isEmpty()) -1 else e[0].code - 0xAC00
        val josa = if (k in 0 until 11172 && k % 28 != 0) "이" else "가"
        return "$h$josa 들어가는 합성 한자"
    }

    companion object {
        private val WS = Regex("\\s")
        private const val CHO = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"

        fun toHira(t: String): String = buildString {
            t.forEach { ch -> append(if (ch in '\u30a1'..'\u30f6') ch - 0x60 else ch) }
        }

        fun choOf(t: String): String = buildString {
            t.forEach { ch ->
                val k = ch.code - 0xAC00
                append(if (k in 0 until 11172) CHO[k / 588] else ch)
            }
        }

        /** 서로게이트 쌍 글자(𦍌 등)도 한 글자로 */
        fun codePoints(s: String): List<String> {
            val out = ArrayList<String>()
            var i = 0
            while (i < s.length) {
                val cp = s.codePointAt(i)
                val n = Character.charCount(cp)
                out.add(s.substring(i, i + n))
                i += n
            }
            return out
        }
    }
}
