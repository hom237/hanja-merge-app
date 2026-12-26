package com.hanjamerge.app

import com.hanjamerge.app.data.HanjaData
import com.hanjamerge.app.data.HanjaParser
import com.hanjamerge.app.game.Outcome
import com.hanjamerge.app.game.Rules
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

/** 합성 규칙이 웹(game.js)과 같은지: 방향 합성 예시 + 웹 merge 로 뽑은 3,000개(merge-cases.json) 판정·문구 */
class GameRulesTest {
    companion object {
        lateinit var d: HanjaData
        lateinit var r: Rules

        @JvmStatic @BeforeClass fun load() {
            val dir = File("src/main/assets/data")
            d = HanjaParser.parse(File(dir, "hanja.json").readText(), File(dir, "exw.json").readText())
            r = Rules(d)
        }
    }

    private fun res(o: Outcome) = (o as? Outcome.Merge)?.res

    @Test fun directions() {
        // 같은 재료라도 방향으로 갈림 (진행현황.md)
        assertEquals("主", res(r.merge("丶", "王", "T", true)))
        assertEquals("玉", res(r.merge("丶", "王", "R", true)))
        assertEquals("員", res(r.merge("口", "貝", "T", true)))
        assertEquals("唄", res(r.merge("口", "貝", "L", true)))
        assertEquals("炎", res(r.merge("火", "火", "C", false)))
        assertEquals("林", res(r.merge("木", "木", "R", true)))
        // 틀린 방향: 튕겨 나가고 붙는 쪽을 알려 줌
        val b = r.merge("口", "貝", "B", true) as Outcome.Bounce
        assertTrue(b.msg!!, b.msg!!.startsWith("이 방향으로는 안 돼요."))
        assertEquals("C", r.relDir(10f, 0f, 0f, 0f))
        assertEquals("R", r.relDir(30f, 5f, 0f, 0f))
        assertEquals("T", r.relDir(5f, -40f, 0f, 0f))
    }

    @Test fun progress() {
        var s = r.fresh()
        assertEquals(d.stages[0].r, s.owned)
        val (s1, newly) = r.syncStages(s)
        assertTrue(newly.isEmpty()); s = s1
        // 힌트 충전: 새 한자 3자마다 1개 (최대 3개)
        s = s.copy(hintN = 1, hintProg = 0)
        val c = r.hintable(s.owned.toSet()).take(3).map { it.c }
        var note: Rules.Note? = null
        c.forEach { val x = r.onNew(s, it); s = x.s; note = x.note }
        assertEquals(2, s.hintN); assertEquals("힌트 1개가 생겼어요!", note!!.title)
        assertNull(r.mate("雨", "力", setOf()))
        assertEquals(true, r.mate("木", "木", setOf()))
        assertEquals(false, r.mate("木", "木", setOf("林", "森")))
        assertEquals("을", r.josa("木", "을", "를")); assertEquals("를", r.josa("火", "을", "를"))
    }

    @Test fun sameAsWeb() {
        val cases = Json.parseToJsonElement(File("src/test/resources/merge-cases.json").readText()).jsonArray
        assertEquals(3000, cases.size)
        var look = 0
        cases.forEachIndexed { i, e ->
            val o = e.jsonObject
            fun s(k: String) = o[k]!!.jsonPrimitive.content
            val rel = s("rel")
            val out = r.merge(s("a"), s("b"), rel, rel != "C", s("rd"))
            val tag = "$i ${s("a")}+${s("b")} $rel"
            when (out) {
                is Outcome.Merge -> { assertEquals(tag, "M", s("k")); assertEquals(tag, s("r"), out.res) }
                is Outcome.Pick -> { assertEquals(tag, "P", s("k")); assertEquals(tag, s("r"), out.opts.joinToString("")) }
                is Outcome.Bounce -> {
                    assertEquals(tag, "B", s("k")); assertEquals(tag, s("dir"), out.dir)
                    assertEquals(tag, s("msg"), out.msg ?: ""); assertEquals(tag, o["buzz"]!!.jsonPrimitive.boolean, out.buzz)
                    if (out.msg!!.contains("헷갈리는")) look++
                }
            }
        }
        assertTrue(look > 100)
    }
}
