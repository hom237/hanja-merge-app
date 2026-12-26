package com.hanjamerge.app.data

import kotlinx.serialization.Serializable

/**
 * 글자 하나 (웹 game.js 의 D[c]).
 * 데이터는 scripts/native-data.mjs 가 web/data 의 js 파일 에서 만든 assets/data/hanja.json.
 */
@Serializable
data class HanjaChar(
    val c: String,
    val hun: String,          // 훈 (한국어 뜻)
    val eum: String,          // 음 (한국어 음)
    val on: String = "",      // 음독(가타카나, ・로 구분)
    val kun: String = "",     // 훈독(히라가나, '.' 뒤는 오쿠리가나)
    val why: String = "",     // 기본 해설
    val base: Boolean = false, // 기본 카드(부수가 되는 글자)
    val rad: String = "",     // 사전식 부수 (radOf)
    val stage: Int = 99,      // 해방 단계 (cstage)
    val p: List<String>? = null, // 합성 재료 두 개
    val t: String? = null,    // 합성 한자 종류: 회의 / 형성 / 회의·형성
    val tt: String? = null,   // 기본 카드 종류: 상형 / 지사 / 통글자 / 부품
    val s: String? = null,    // 소리를 맡은 재료
    val v: List<String>? = null, // [원래 모양, 들어가며 바뀐 모양]
    val vr: String? = null,   // 부수로 쓰일 때 모양 설명
    val auto: Boolean = false, // 자동으로 만든 해설
    val pos: List<String>? = null, // 두 재료 자리 (L·R·T·B·O·I)
) {
    /** "나무 목" */
    val ko: String get() = "$hun $eum"

    /** 글자 위 후리가나: 훈독 첫 번째(오쿠리가나 빼고), 없으면 음독 첫 번째 (웹 furi) */
    val furi: String
        get() {
            val k = kun.split('・').first()
            return if (k.isNotEmpty()) k.substringBefore('.') else on.split('・').first()
        }
}

@Serializable
data class StageDef(val n: String, val need: Int, val r: List<String>, val comps: List<String>)

@Serializable
data class RadGroup(val r: String, val name: String = "", val v: String? = null, val cs: List<String>)

@Serializable
data class HanjaFile(val chars: List<HanjaChar>, val stages: List<StageDef>, val radGroups: List<RadGroup>)

/** 예시 단어: [단어, 읽기, 뜻] */
data class ExampleWord(val word: String, val reading: String, val meaning: String)

/** KanjiVG 획: 획마다 [x,y,x,y,…] (109×109 좌표), 부품마다 이름과 획 번호 */
@Serializable
data class KvEntry(val s: List<List<Int>>, val p: List<KvPart> = emptyList())

@Serializable
data class KvPart(val e: String, val s: List<Int>)

/** 앱이 쓰는 데이터 묶음 */
class HanjaData(
    val chars: List<HanjaChar>,
    val stages: List<StageDef>,
    val radGroups: List<RadGroup>,
    val exw: Map<String, List<ExampleWord>>,
) {
    val byC: Map<String, HanjaChar> = chars.associateBy { it.c }
    val order: Map<String, Int> = chars.withIndex().associate { it.value.c to it.index }
    val comps: List<HanjaChar> = chars.filter { !it.base && it.p != null }
    val baseCount: Int = chars.count { it.base }

    /** 이 글자가 재료로 들어가는 합성 한자 */
    private val usesMap: Map<String, List<HanjaChar>> by lazy {
        val m = HashMap<String, MutableList<HanjaChar>>()
        comps.forEach { x -> x.p!!.distinct().forEach { m.getOrPut(it) { mutableListOf() }.add(x) } }
        m
    }

    fun uses(c: String): List<HanjaChar> = usesMap[c].orEmpty()
    operator fun get(c: String): HanjaChar? = byC[c]
}
