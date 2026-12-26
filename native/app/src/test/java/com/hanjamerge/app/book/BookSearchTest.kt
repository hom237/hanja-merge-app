package com.hanjamerge.app.book

import com.hanjamerge.app.data.HanjaData
import com.hanjamerge.app.data.HanjaParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

/** 도감 검색이 웹(game.js bookSearch)과 같게 동작하는지 — 실제 데이터(scripts/native-data.mjs 결과)로 */
class BookSearchTest {
    companion object {
        lateinit var d: HanjaData
        lateinit var s: BookSearch

        @BeforeClass @JvmStatic
        fun load() {
            val dir = File("src/main/assets/data")
            d = HanjaParser.parse(File(dir, "hanja.json").readText(), File(dir, "exw.json").readText())
            s = BookSearch(d)
        }
    }

    @Test fun 데이터_글자수() {
        assertEquals(2394, d.chars.size)
        assertEquals("나무 목", d["木"]!!.ko)
        assertEquals("き", d["木"]!!.furi)
    }

    @Test fun 빈_검색어는_전체() {
        assertNull(s.search(""))
        assertNull(s.search("  "))
    }

    @Test fun 한자로_찾기() {
        val r = s.search("木")!!
        assertEquals(BookSearch.Mode.HANJA, r.mode)
        assertEquals(listOf("木"), r.main)
        assertTrue("林" in r.sub)
        assertEquals("木이 들어가는 합성 한자", s.subTitle(r))
    }

    @Test fun 훈음으로_찾기() {
        assertEquals("木", s.search("나무목")!!.main.first())
        assertTrue("木" in s.search("나무")!!.main)
        assertTrue("木" in s.search("목")!!.main)
    }

    @Test fun 초성으로_찾기() {
        val r = s.search("ㄴㅁㅁ")!!
        assertEquals(BookSearch.Mode.KO, r.mode)
        assertEquals("木", r.main.first())
    }

    @Test fun 가나로_찾기() {
        assertTrue("木" in s.search("き")!!.main)
        assertEquals(s.search("き")!!.main, s.search("キ")!!.main)
        assertTrue("木" in s.search("もく")!!.main)
        assertTrue("休" in s.search("やすむ")!!.main)
    }

    @Test fun 부수_다른_모양() {
        // 辶 로 쳐도 ⻌ 로 찾음
        assertEquals(s.search("⻌")!!.main, s.search("辶")!!.main)
    }

    @Test fun 없는_글자() {
        assertEquals(0, s.search("xyz")!!.size)
    }
}
