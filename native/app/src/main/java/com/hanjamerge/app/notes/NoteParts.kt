package com.hanjamerge.app.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hanjamerge.app.data.HanjaChar
import com.hanjamerge.app.detail.kunShow
import com.hanjamerge.app.srs.Srs
import com.hanjamerge.app.ui.components.hzStyle
import com.hanjamerge.app.ui.theme.Hz

/** 단어장에서 쓰는 색 (web/style.css 의 .nTag · .nGrade · .nCnt 등) */
object Nc {
    val NewBlue = Color(0xFF3D6FB4)
    val LrnRed = Color(0xFFC0412F)
    val RevGreen = Color(0xFF3F8A4A)
    val AgainBg = Color(0xFFF3D6CF); val AgainFg = Color(0xFF9C2F22)
    val HardBg = Color(0xFFF2E3C4); val HardFg = Color(0xFF7A5413)
    val GoodBg = Color(0xFFD8E7D3); val GoodFg = Color(0xFF2F6B35)
    val EasyBg = Color(0xFFD6E3F0); val EasyFg = Color(0xFF244F7A)
    val NewTagBg = Color(0xFFEBE2CF); val NewTagFg = Color(0xFF8A7A5A)
    val NewDayBg = Color(0xFFE9DCC2)
    val Check = Color(0xFFB9A988)
    /** 기억 막대 색: 다시 익힘 · 약함 · 보통 · 튼튼 */
    val Lv = listOf(Color(0xFFC0412F), Color(0xFFC8653A), Color(0xFFD09A2C), Color(0xFF3D8B4A))
    /** 학습률 4단계: 모름 · 어려움 · 쉬움 · 완전쉬움 */
    val Stat = listOf("모름" to Color(0xFFC0412F), "어려움" to Color(0xFFD09A2C), "쉬움" to Color(0xFF3F8A4A), "완전쉬움" to Color(0xFF2F6AA6))
    val BarBg = Color(0xFFEADFCA)
    val Dark = Color(0xFF2D2620)
}

/** 종이 카드 바탕: 아래로 2dp 그림자 + 둥근 모서리 */
fun Modifier.paperCard(radius: Int = 14, bg: Color = Hz.Card, shadow: Int = 2): Modifier =
    this.drawBehind {
        drawRoundRect(Hz.Paper2, topLeft = Offset(0f, shadow.dp.toPx()), size = size, cornerRadius = CornerRadius(radius.dp.toPx()))
    }.clip(RoundedCornerShape(radius.dp)).background(bg)

/** 단어장 미리보기: 앞 네 글자를 2×2 로 (없으면 ？) */
@Composable
fun NoteThumb(cs: List<String>, w: Int = 56, h: Int = 48) {
    Box(Modifier.size(w.dp, h.dp).paperCard(10), contentAlignment = Alignment.Center) {
        if (cs.isEmpty()) Text("？", style = hzStyle(17), color = Color(0xFFC8B894))
        else Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            cs.take(4).chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { row.forEach { Text(it, style = hzStyle(17).copy(lineHeight = 19.sp), color = Hz.Ink) } }
            }
        }
    }
}

/** 목록 카드 하나: 한자 · 훈음 · 읽기 (+ 꼬리표·기억 막대 / 고르기 동그라미) */
@Composable
fun NoteCard(x: HanjaChar, onClick: (() -> Unit)?, modifier: Modifier = Modifier, tag: Srs.TagInfo? = null, check: Boolean? = null) {
    Box(
        modifier
            .fillMaxWidth()
            .paperCard(14)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 8.dp, horizontal = 2.dp),
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(x.c, style = hzStyle(34).copy(lineHeight = 38.sp), color = Hz.Ink)
            Text(x.ko, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Hz.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            Text(
                if (x.on.isNotEmpty()) x.on else kunShow(x.kun).text,
                fontSize = 10.5.sp, color = Hz.Ink2, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            if (tag?.bar != null) Spacer3()
        }
        if (tag != null) {
            val (label, bg, fg) = when (tag.tag) {
                Srs.Tag.NEW -> Triple("새", Nc.NewTagBg, Nc.NewTagFg)
                Srs.Tag.AGAIN -> Triple("다시", Nc.AgainBg, Nc.AgainFg)
                Srs.Tag.LEARN -> Triple("학습", Nc.AgainBg, Nc.AgainFg)
                Srs.Tag.DUE -> Triple("복습", Nc.HardBg, Nc.HardFg)
                Srs.Tag.NONE -> Triple("", Color.Transparent, Color.Transparent)
            }
            if (label.isNotEmpty()) Text(
                label, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = fg,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 0.dp, end = 3.dp).clip(RoundedCornerShape(8.dp)).background(bg).padding(horizontal = 6.dp, vertical = 1.dp),
            )
            tag.bar?.let { p ->
                Box(Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp).fillMaxWidth().height(3.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x1A503719))) {
                    Box(Modifier.fillMaxWidth(p).height(3.dp).background(Nc.Lv[tag.level]))
                }
            }
        }
        if (check != null) {
            Box(
                Modifier.align(Alignment.TopStart).padding(start = 4.dp).size(22.dp).clip(CircleShape)
                    .background(if (check) Hz.Bp else Color.White.copy(alpha = .7f))
                    .then(if (check) Modifier else Modifier.drawBehind { drawCircle(Nc.Check, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx())) }),
                contentAlignment = Alignment.Center,
            ) { if (check) Text("✓", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.ExtraBold) }
        }
    }
}

@Composable private fun Spacer3() = Box(Modifier.height(4.dp))

/** 빈 화면 안내 */
@Composable
fun Empty(t: String, modifier: Modifier = Modifier) =
    Text(t, fontSize = 13.5.sp, color = Hz.Ink2, textAlign = TextAlign.Center, lineHeight = 23.sp, modifier = modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 8.dp))

/** 위 탭 (웹 .bpSort .nModes): 📋 목록 · 🃏 맞히기 · ✍️ 써 보기 (badge = 맞히기·써 보기 오늘 볼 카드 수) */
@Composable
fun ModeTabs(mode: String, badge: Pair<Int, Int>, onMode: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Hz.SortBg).padding(3.dp)) {
        listOf("list" to "📋 목록", "flip" to "🃏 맞히기", "write" to "✍️ 써 보기").forEach { (k, l) ->
            val on = k == mode
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) Hz.Card else Color.Transparent).clickable { onMode(k) }.padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(l, fontSize = 13.5.sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold, color = if (on) Hz.Ink else Hz.Ink2, maxLines = 1)
                val b = when (k) { "flip" -> badge.first; "write" -> badge.second; else -> 0 }
                if (b > 0) Text(
                    "$b", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                    modifier = Modifier.padding(start = 5.dp).clip(RoundedCornerShape(9.dp)).background(Hz.Seal).padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
        }
    }
}
