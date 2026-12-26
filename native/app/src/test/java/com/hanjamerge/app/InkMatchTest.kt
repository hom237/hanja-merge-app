package com.hanjamerge.app

import com.hanjamerge.app.data.HanjaData
import com.hanjamerge.app.data.HanjaParser
import com.hanjamerge.app.data.KvEntry
import com.hanjamerge.app.ink.InkMatch
import com.hanjamerge.app.ink.Stroke
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

/** 손글씨 채점이 웹(game.js)과 같은지: 정답 획 그대로·획순 바꿈·획 빠짐 + 웹에서 뽑은 시험 글씨 결과(ink-cases.json) */
class InkMatchTest {
    companion object {
        lateinit var d: HanjaData
        lateinit var kv: Map<String, KvEntry>
        lateinit var m: InkMatch

        @JvmStatic @BeforeClass fun load() {
            val dir = File("src/main/assets/data")
            d = HanjaParser.parse(File(dir, "hanja.json").readText(), File(dir, "exw.json").readText())
            kv = HanjaParser.parseKv(File(dir, "kv.json").readText())
            m = InkMatch(d, kv)
        }
    }

    private fun tplStrokes(c: String): List<Stroke> =
        kv[c]!!.s.map { st -> (st.indices step 2).map { doubleArrayOf(st[it] / 109.0, st[it + 1] / 109.0) } }

    @Test fun exactTemplateIsOk() {
        for (c in listOf("明", "心", "言", "力", "目", "永")) {
            val st = tplStrokes(c)
            val g = m.diagWrite(st, c, true, null, false, listOf(c))
            assertEquals(c, "ok", g.kind)
            assertEquals(c, c, m.recognizeIn(st, listOf("明", "朋", "日", "月", "心", "言", "力", "目", "永", "水", "刀", c), 3)[0].c)
            assertTrue(m.judgeOld(st, c, listOf("日", "月", "朋")))
        }
    }

    @Test fun swappedOrder() {
        val st = tplStrokes("明").toMutableList()
        val t = st[0]; st[0] = st[1]; st[1] = t
        val g = m.diagWrite(st, "明", true, null, false, emptyList())
        assertEquals("order", g.kind)
        assertEquals("1번 획 차례에 2번 획을 먼저 썼어요", g.msgs[0])
    }

    @Test fun reversedStroke() {
        val st = tplStrokes("十").toMutableList()
        st[0] = st[0].asReversed()
        val g = m.diagWrite(st, "十", true, null, false, emptyList())
        assertEquals("order", g.kind)
        assertEquals("1번 획을 반대 방향으로 그었어요", g.msgs[0])
    }

    @Test fun missingStroke() {
        val st = tplStrokes("目").dropLast(1)
        assertEquals(listOf("획이 1개 모자라요"), m.diagWrite(st, "目", false, null, false, emptyList()).msgs)
    }

    @Test fun mlRank() {
        assertTrue(m.mlRankOk(listOf("明", "朋"), "明", 3))
        assertTrue(m.mlRankOk(listOf("朋", "明"), "明", 8))       // 2위 + 획수 맞음
        assertFalse(m.mlRankOk(listOf("朋", "明"), "明", 7))      // 2위인데 획수 다름
        assertFalse(m.mlRankOk(listOf("士", "土"), "土", 3))      // 앞에 헷갈리는 짝
        assertFalse(m.mlRankOk(listOf("a", "b", "c", "明"), "明", 8))
        assertEquals(258, InkMatch.MLK_WEAK.size)
        // ML Kit 이 아니라고 하면(모르는 글자 아님) 틀림
        assertFalse(m.judge(tplStrokes("明"), "明", listOf("朋"), emptyList()).ok)
    }

    /** 웹 diagWrite 로 채점한 시험 글씨(흔들기·획순 바꿈·방향·빠진 획·작게 쓰기·다른 글자·부품 자리 바꿈) 와 결과가 같은지 */
    @Test fun sameAsWeb() {
        val cases = Json.parseToJsonElement(File("src/test/resources/ink-cases.json").readText()).jsonArray
        assertTrue(cases.size > 50)
        var swaps = 0
        cases.forEach { e ->
            val o = e.jsonObject
            val c = o["c"]!!.jsonPrimitive.content
            val st = o["st"]!!.jsonArray.map { s -> s.jsonArray.map { p -> p.jsonArray.let { doubleArrayOf(it[0].jsonPrimitive.double, it[1].jsonPrimitive.double) } } }
            val ml = o["ml"]?.takeIf { it !is JsonNull }?.jsonArray?.map { it.jsonPrimitive.content }
            val owned = d.chars.map { it.c }
            val g = m.diagWrite(st, c, o["recOk"]!!.jsonPrimitive.boolean, ml, o["mlNo"]!!.jsonPrimitive.boolean, owned)
            assertEquals(c, o["kind"]!!.jsonPrimitive.content, g.kind)
            assertEquals(c, o["msg"]!!.jsonPrimitive.content, g.msgs.joinToString("|"))
            if (g.msgs.any { it.startsWith("부품 자리") }) swaps++
        }
        assertEquals(2, swaps)
    }
}
