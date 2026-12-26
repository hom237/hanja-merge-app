package com.hanjamerge.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hanjamerge.app.data.HanjaChar
import com.hanjamerge.app.ui.theme.HanjaFont
import com.hanjamerge.app.ui.theme.Hz

/** 한자 글꼴 텍스트 스타일 */
fun hzStyle(size: Int, weight: FontWeight = FontWeight.Black) =
    TextStyle(fontFamily = HanjaFont, fontWeight = weight, fontSize = size.sp, lineHeight = (size * 1.15).sp)

/** 도감 카드: 위에 후리가나, 가운데 한자, 아래 한국어 훈음 (웹 .card) */
@Composable
fun HanjaCard(x: HanjaChar, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .fillMaxWidth()
            .drawBehind {   // 아래로 2dp 그림자 (box-shadow: 0 2px 0 paper2)
                drawRoundRect(Hz.Paper2, topLeft = Offset(0f, 2.dp.toPx()), size = size, cornerRadius = CornerRadius(14.dp.toPx()))
            }
            .clip(shape)
            .background(if (x.base) Hz.Card else Hz.CardComp)
            .clickable(onClick = onClick)
            .padding(top = 5.dp, bottom = 7.dp, start = 2.dp, end = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(x.furi, style = hzStyle(10, FontWeight.Medium), color = Hz.Ink, maxLines = 1, overflow = TextOverflow.Clip)
        Text(x.c, style = hzStyle(34), color = Hz.Ink)
        Text(
            x.ko, fontSize = 11.5.sp, color = Hz.Ink2, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 1.dp, start = 2.dp, end = 2.dp),
        )
    }
}

/**
 * 아직 못 모은 글자 (웹 card .locked): 기본 카드는 흐린 글자 + 🔒, 합성 한자는 ？ + '부품 + ?'(해방된 단계) · 🔒.
 * can = 지금 가진 카드로 만들 수 있음 → 금색 테
 */
@Composable
fun LockedCard(c: String, base: Boolean, sub: String, can: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .fillMaxWidth()
            .height(78.dp)
            .clip(shape)
            .background(androidx.compose.ui.graphics.Color(0xFFEFE5D0))
            .then(if (can) Modifier.border(2.dp, Hz.Gold, shape) else Modifier.border(1.5.dp, Hz.Dash, shape))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(if (base) c else "？", style = hzStyle(30), color = Hz.Ink2.copy(alpha = if (base) .35f else .8f))
        Text(sub, style = hzStyle(11, FontWeight.Medium), color = Hz.Ink2, maxLines = 1)
    }
}
