package com.hanjamerge.app.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke as PenStroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hanjamerge.app.ui.theme.Hz
import kotlin.math.hypot

/** 쓰기 칸 상태: 쓴 획들 (점은 칸 기준 0~1 + 시각) */
@Stable
class PadState {
    val strokes = mutableStateListOf<List<InkPoint>>()
    /** 칸 한 변(px) — ML Kit writing area 로 넘김 */
    var sizePx by mutableStateOf(0f)
    fun undo() { if (strokes.isNotEmpty()) strokes.removeAt(strokes.size - 1) }
    fun clear() = strokes.clear()
    /** 획 비교용 (x, y) */
    fun forMatch(): List<Stroke> = strokes.map { st -> st.map { doubleArrayOf(it.x.toDouble(), it.y.toDouble()) } }
}

/**
 * 손글씨 칸 (웹 mkPad): 十 점선 안내 + 먹색 획. enabled=false 면 못 씀(제출 뒤).
 * 오른쪽 위에 'n획 / 총획' 표시.
 */
@Composable
fun WritePad(state: PadState, size: Dp, need: Int, enabled: Boolean = true, guide: String? = null, onStroke: () -> Unit = {}) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier.size(size).clip(shape).background(Hz.Fig).border(2.dp, Hz.Paper2, shape),
    ) {
        // 도면 밑그림 (흐린 파랑)
        if (guide != null) Text(
            guide, style = com.hanjamerge.app.ui.components.hzStyle((size.value * .8f).toInt()).copy(lineHeight = (size.value * .95f).sp),
            color = Color(0x261F4F7A), modifier = Modifier.align(Alignment.Center),
        )
        Canvas(
            Modifier.size(size).pointerInput(enabled) {
                if (!enabled) return@pointerInput
                state.sizePx = this.size.width.toFloat()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val w = this.size.width.toFloat(); val h = this.size.height.toFloat()
                    fun pt(o: Offset) = InkPoint((o.x / w).coerceIn(0f, 1f), (o.y / h).coerceIn(0f, 1f), System.currentTimeMillis())
                    val cur = mutableStateListOf(pt(down.position))
                    val idx = state.strokes.size
                    state.strokes.add(cur)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        ch.consume()
                        cur.add(pt(ch.position))
                    }
                    // 다 그은 획은 고정된 목록으로 바꿔 둠
                    if (idx < state.strokes.size) state.strokes[idx] = cur.toList()
                    onStroke()
                }
            },
        ) {
            val S = this.size.width
            // 十 안내선
            val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))
            val g = Hz.Seal.copy(alpha = .28f); val gw = 1.2.dp.toPx(); val m = 8.dp.toPx()
            drawLine(g, Offset(S / 2, m), Offset(S / 2, S - m), gw, pathEffect = dash)
            drawLine(g, Offset(m, S / 2), Offset(S - m, S / 2), gw, pathEffect = dash)
            val lw = S * 0.045f
            state.strokes.forEach { st ->
                if (st.isEmpty()) return@forEach
                var len = 0f
                for (k in 1 until st.size) len += hypot(st[k].x - st[k - 1].x, st[k].y - st[k - 1].y)
                if (len * S < 1.5f) { drawCircle(Hz.Ink, lw / 2, Offset(st[0].x * S, st[0].y * S)); return@forEach }
                val p = Path().apply { st.forEachIndexed { k, q -> if (k == 0) moveTo(q.x * S, q.y * S) else lineTo(q.x * S, q.y * S) } }
                drawPath(p, Hz.Ink, style = PenStroke(lw, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        val n = state.strokes.size
        Text(
            if (need > 0) "${n}획 / ${need}획" else "${n}획", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(99.dp))
                .background(if (n == 0) Color(0xFFCBBD9F) else Hz.Ink).padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}
