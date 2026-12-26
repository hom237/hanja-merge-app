package com.hanjamerge.app

import com.hanjamerge.app.data.HanjaData
import com.hanjamerge.app.data.HanjaParser
import com.hanjamerge.app.data.KvEntry
import com.hanjamerge.app.game.Rules
import com.hanjamerge.app.game.WriterLogic
import com.hanjamerge.app.ink.InkMatch
import com.hanjamerge.app.ink.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

/** 한자 쓰기(도면) 판정: 가진 한자를 바르게 쓰면 초록 도면, 획수가 모자라면 아님, 도면 묶음 */
class WriterLogicTest {
    companion object {
        lateinit var d: HanjaData
        lateinit var kv: Map<String, KvEntry>
        lateinit var w: WriterLogic

        @JvmStatic @BeforeClass fun load() {
            val dir = File("src/main/assets/data")
            d = HanjaParser.parse(File(dir, "hanja.json").readText(), File(dir, "exw.json").readText())
            kv = HanjaParser.parseKv(File(dir, "kv.json").readText())
            w = WriterLogic(d, InkMatch(d, kv))
        }
    }

    private fun tpl(c: String): List<Stroke> =
        kv[c]!!.s.map { st -> (st.indices step 2).map { doubleArrayOf(st[it] / 109.0, st[it + 1] / 109.0) } }

    private val owned = listOf("木", "火", "林", "炎", "口", "日", "月", "明")

    @Test fun judge() {
        val st = tpl("林")
        val rd = w.read(st, owned, null)
        assertEquals("林", rd.allRes.first().c)
        assertEquals("林", w.judge(st, null, null, rd, null, owned))
        assertEquals("林", w.judge(st, null, listOf("林", "材"), rd, null, owned))   // ML Kit 1위 + 획수 같음
        assertNull(w.judge(st.dropLast(1), null, null, w.read(st.dropLast(1), owned, null), null, owned))
        // 도면을 깔고 쓰기
        assertEquals("明", w.judge(tpl("明"), "明", null, w.read(tpl("明"), owned, "明"), null, owned))
        assertNull(w.judge(tpl("明").take(3), "明", null, w.read(emptyList(), owned, "明"), null, owned))
        assertEquals("明", w.order(emptyList(), "明", null, w.read(emptyList(), owned, "明"), emptySet(), owned).first())
    }

    @Test fun groups() {
        val g = w.groups("rad", owned)
        val all = g.flatMap { it.items }
        assertEquals(owned.toSet(), all.toSet())
        assertTrue(g.first { it.r == "木" }.items.first() == "木")   // 부수 글자가 묶음 맨 앞
        assertEquals(owned.asReversed(), w.groups("new", owned)[0].items)
        assertTrue(w.groups("str", owned).zipWithNext().all { (a, b) -> w.strokes(a.items[0]) < w.strokes(b.items[0]) })
    }

    @Test fun lockScan() {
        // 아직 없는 한자(森)를 바르게 쓰면 🔒 안내
        val st = tpl("森")
        val rd = w.read(st, owned, null)
        assertEquals("森", w.lockScan(st, rd, owned.toSet()))
        assertEquals(true, Rules(d).lockInfo("森", com.hanjamerge.app.game.GameSave()).isNotEmpty())
    }
}
