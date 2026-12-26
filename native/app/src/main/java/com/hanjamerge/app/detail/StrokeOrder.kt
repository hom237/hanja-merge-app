package com.hanjamerge.app.detail

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hanjamerge.app.data.HanjaChar
import com.hanjamerge.app.data.HanjaData
import com.hanjamerge.app.data.KvEntry
import com.hanjamerge.app.ui.components.hzStyle
import com.hanjamerge.app.ui.theme.Hz

/** 획 색 범례 한 줄 */
data class Legend(val color: Color, val el: String, val name: String, val count: Int)

/** 부수 변형 → 원래 글자 (웹 VARMAP) */
private val VARMAP = mapOf(
    "亻" to "人", "氵" to "水", "忄" to "心", "牜" to "牛", "礻" to "示", "衤" to "衣", "刂" to "刀", "⺮" to "竹", "𦍌" to "羊",
    "扌" to "手", "灬" to "火", "犭" to "犬", "⺨" to "犬", "⺼" to "肉", "訁" to "言", "釒" to "金", "飠" to "食", "糹" to "糸",
    "罒" to "目", "𤣩" to "王", "⺌" to "小", "⻖" to "阝", "⻏" to "阝", "辶" to "⻌", "⻍" to "⻌", "艸" to "艹", "攴" to "攵",
)
private val PCOL = listOf(Hz.Mean, Hz.PartAlt)

/**
 * 획마다 색과 범례 — 웹 kvFigure 와 같은 규칙.
 * 합성 한자면 획 데이터의 부품을 레시피 재료와 짝지어 뜻(파랑)·소리(빨강) 또는 첫째·둘째 재료 색으로 칠함.
 */
fun strokeColors(x: HanjaChar, k: KvEntry, d: HanjaData): Pair<List<Color>, List<Legend>> {
    val col = MutableList(k.s.size) { Hz.Ink }
    val legend = mutableListOf<Legend>()
    val p = x.p
    if (!x.base && p != null && p.size == 2 && k.p.size == 2) {
        val used = booleanArrayOf(false, false)
        k.p.forEach { pt ->
            var el = VARMAP[pt.e] ?: pt.e
            if (x.v != null && x.v.getOrNull(1) == pt.e) el = x.v[0]
            if (pt.e == "月" && "肉" in p && "月" !in p) el = "肉"
            var idx = p.indices.firstOrNull { p[it] == el && !used[it] } ?: -1
            val match = idx >= 0
            if (!match) idx = if (used[0]) 1 else 0
            used[idx] = true
            val role = x.s?.let { if (p[idx] == it) "snd" else "mean" }
            val color = when (role) { "snd" -> Hz.Snd; "mean" -> Hz.Mean; else -> PCOL[idx] }
            pt.s.forEach { if (it in col.indices) col[it] = color }
            val name = when {
                pt.e == "⻖" -> "언덕 부 (왼쪽에 붙은 阝)"
                pt.e == "⻏" -> "고을 읍 (오른쪽에 붙은 阝)"
                match -> d[p[idx]]!!.ko + if (pt.e != p[idx]) " (${p[idx]}의 변형)" else ""
                else -> d[el]?.ko ?: d[pt.e]?.ko ?: ""
            }
            legend += Legend(color, pt.e, name, pt.s.size)
        }
    }
    return col to legend
}

/** 획순 그림: 한 획씩 그려 지는 애니메이션 + 획 번호. 누르면 처음부터 다시 */
@Composable
fun StrokeOrderFigure(x: HanjaChar, k: KvEntry, d: HanjaData) {
    val (colors, legend) = remember(x.c) { strokeColors(x, k, d) }
    val n = k.s.size
    val progress = remember(x.c) { Animatable(0f) }
    var replay by remember(x.c) { mutableIntStateOf(0) }
    LaunchedEffect(x.c, replay) {
        progress.snapTo(0f)
        progress.animateTo(n.toFloat(), tween(durationMillis = 420 * n + 200, easing = LinearEasing))
    }
    val measurer = rememberTextMeasurer()
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(150.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Hz.Fig)
                .border(2.dp, Hz.Paper2, RoundedCornerShape(14.dp))
                .clickable { replay++ },
        ) {
            Canvas(Modifier.size(150.dp)) {
                val sc = size.width / 109f
                val w = 5f * sc
                val prog = progress.value
                // 연한 밑그림
                k.s.forEach { st -> drawStroke(st, 1f, sc, Hz.Paper2, w) }
                k.s.forEachIndexed { i, st ->
                    val f = (prog - i).coerceIn(0f, 1f)
                    if (f > 0f) drawStroke(st, f, sc, colors[i], w)
                }
                // 획 번호 (시작점), 그려지기 시작한 획만
                k.s.forEachIndexed { i, st ->
                    if (prog > i && st.size >= 2) {
                        val lay = measurer.measure(
                            (i + 1).toString(),
                            TextStyle(fontSize = (8f * sc).toSp(), fontWeight = FontWeight.ExtraBold, color = colors[i]),
                        )
                        val cx = st[0] * sc - lay.size.width / 2f
                        val cy = st[1] * sc - lay.size.height / 2f
                        drawCircle(Hz.Fig.copy(alpha = .85f), radius = lay.size.height / 2.2f, center = Offset(st[0] * sc, st[1] * sc))
                        drawText(lay, topLeft = Offset(cx, cy))
                    }
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text("획순 · 총 ${n}획", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Hz.Ink)
            if (legend.isEmpty()) Text("숫자 = 쓰는 순서", fontSize = 12.sp, color = Hz.Ink2, lineHeight = 20.sp)
            legend.forEach { l ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 3.dp)) {
                    Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(l.color))
                    Spacer(Modifier.width(5.dp))
                    Text(l.el, style = hzStyle(15), color = Hz.Ink)
                    Text(" ${l.name} · ${l.count}획", fontSize = 12.sp, color = Hz.Ink2)
                }
            }
            Text("그림을 누르면 다시 그려요", fontSize = 11.sp, color = Hz.Ink2.copy(alpha = .7f), modifier = Modifier.padding(top = 6.dp))
        }
    }
}

/** 점 [x,y,x,y,…] 획을 앞에서부터 f(0~1) 만큼 그림 */
private fun DrawScope.drawStroke(pts: List<Int>, f: Float, sc: Float, color: Color, w: Float) {
    val m = pts.size / 2
    if (m < 2) return
    val last = f * (m - 1)
    val path = Path()
    path.moveTo(pts[0] * sc, pts[1] * sc)
    val whole = last.toInt()
    for (j in 1..whole) path.lineTo(pts[2 * j] * sc, pts[2 * j + 1] * sc)
    val frac = last - whole
    if (whole < m - 1 && frac > 0f) {
        val ax = pts[2 * whole] * sc; val ay = pts[2 * whole + 1] * sc
        val bx = pts[2 * whole + 2] * sc; val by = pts[2 * whole + 3] * sc
        path.lineTo(ax + (bx - ax) * frac, ay + (by - ay) * frac)
    }
    drawPath(path, color, style = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
