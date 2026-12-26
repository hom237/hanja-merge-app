package com.hanjamerge.app.srs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** 간격 반복 계산 — 웹 game.js srNext 등과 같은지 (웹과 7,500단계 무작위 비교도 통과: PR 설명 참고) */
class SrsTest {
    private val seoul = ZoneId.of("Asia/Seoul")
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int = 0) =
        LocalDateTime.of(y, mo, d, h, mi).atZone(seoul).toInstant().toEpochMilli()

    @Before fun zone() { Srs.zone = seoul }

    @Test fun 하루는_새벽_4시에_바뀜() {
        assertEquals(at(2026, 12, 26, 4), Srs.day(at(2026, 12, 26, 15)))
        assertEquals(at(2026, 12, 25, 4), Srs.day(at(2026, 12, 26, 3, 59)))
        assertEquals(at(2026, 12, 26, 4), Srs.day(at(2026, 12, 26, 4)))
    }

    @Test fun 새_카드_학습_단계() {
        val now = at(2026, 12, 26, 12)
        val a = Srs.next(null, 3, now)            // 괜찮음 → 10분 뒤 (단계 1)
        assertEquals(1, a.q); assertEquals(1, a.s); assertEquals(now + 10 * Srs.MIN, a.d)
        val b = Srs.next(a, 3, a.d)               // 한 번 더 괜찮음 → 졸업 1일
        assertEquals(2, b.q); assertEquals(1, b.i); assertEquals(at(2026, 12, 27, 4), b.d)
        val c = Srs.next(null, 4, now)            // 쉬움 → 바로 4일
        assertEquals(4, c.i)
        val h = Srs.next(null, 2, now)            // 어려움 → 5.5분
        assertEquals(now + 330_000L, h.d)
    }

    @Test fun 복습에서_잊으면_다시_익히기() {
        val now = at(2026, 12, 26, 12)
        val r = SrsCard(q = 2, i = 10, e = 2.5, d = now - 1, t = now - 10 * Srs.DAY)
        val x = Srs.next(r, 1, now)
        assertEquals(3, x.q); assertEquals(1, x.l); assertEquals(2.3, x.e, 1e-9); assertEquals(now + 10 * Srs.MIN, x.d)
        val y = Srs.next(x, 3, x.d)               // 다시 익히기 끝 → 간격 li(1일)
        assertEquals(2, y.q); assertEquals(1, y.i)
        val z = Srs.next(r, 3, now)               // 괜찮음: 10 × 2.5 = 25일
        assertEquals(25, z.i)
        val e = Srs.next(r, 4, now)               // 쉬움: max(26, 32.5) → 33일, e +0.15
        assertEquals(33, e.i); assertEquals(2.65, e.e, 1e-9)
    }

    @Test fun 때가_안_된_복습_연습은_일정_그대로() {
        val now = at(2026, 12, 26, 12)
        val r = SrsCard(q = 2, i = 10, d = now + Srs.DAY)
        assertNull(Srs.grade(r, 3, now))
        assertEquals(3, Srs.grade(r, 1, now)!!.q)
        assertEquals("그대로", Srs.ivText(r, 3, now))
    }

    @Test fun 하루_새_글자_제한과_묶음() {
        val now = at(2026, 12, 26, 12)
        val cards = mapOf(
            "火" to SrsCard(q = 2, i = 3, d = now - 1, t = now - 3 * Srs.DAY),
            "水" to SrsCard(q = 1, s = 0, d = now + 5 * Srs.MIN),
            "土" to SrsCard(q = 1, s = 0, d = now + 60 * Srs.MIN),   // 20분보다 뒤 → 오늘 묶음에 없음
            "石" to SrsCard(q = 2, i = 3, d = now + Srs.DAY),
        )
        val cs = listOf("木", "火", "水", "土", "石", "日", "月")
        val p = Srs.pools(cs, { cards[it] }, newDay = 2, newUsed = 1, now = now)
        assertEquals(listOf("木"), p.nw)          // 하루 2자 중 1자 썼음
        assertEquals(listOf("水"), p.lrn)
        assertEquals(listOf("火"), p.rev)
        assertEquals(3, Srs.pools(cs, { cards[it] }, newDay = 0, newUsed = 99, now = now).nw.size)   // 제한 없음
        // 때가 된 학습 카드가 없으면 복습/새 글자, 그것도 없으면 곧 나올 학습 카드
        assertEquals('r', Srs.pick(p, { cards[it] }, now) { 0.99 }.k)
        assertEquals('n', Srs.pick(p, { cards[it] }, now) { 0.0 }.k)
        val only = Pools(emptyList(), listOf("水"), emptyList())
        assertEquals("水", Srs.pick(only, { cards[it] }, now).c)
    }

    @Test fun 간격_글자() {
        assertEquals("5일", Srs.span(5))
        assertEquals("1달", Srs.span(30))
        assertEquals("1.5달", Srs.span(45))
        assertEquals("2.7년", Srs.span(1000))
    }

    @Test fun 학습률() {
        val f = mapOf("a" to SrsCard(q = 2, i = 3), "b" to SrsCard(q = 2, i = 10), "c" to SrsCard(q = 2, i = 30), "d" to SrsCard(q = 1))
        val st = Srs.stat(listOf("a", "b", "c", "d"), { f[it] }, { null })
        assertEquals(listOf(1, 1, 1, 1), st.levels.toList())
        assertEquals(50, st.flipPct)   // (1 + 2 + 3) / 12
    }
}
