package com.hanjamerge.app.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hanjamerge.app.data.HanjaChar
import com.hanjamerge.app.data.HanjaData
import com.hanjamerge.app.data.HanjaRepository
import com.hanjamerge.app.notes.SaveButton
import com.hanjamerge.app.notes.SaveSheet
import com.hanjamerge.app.notes.hzText
import com.hanjamerge.app.ui.components.Btn
import com.hanjamerge.app.ui.components.hzStyle
import com.hanjamerge.app.ui.theme.HanjaFont
import com.hanjamerge.app.ui.theme.Hz

/** 글자 종류 배지 (웹 TYPE) */
private val TYPE = mapOf(
    "통글자" to ("통글자 · 통째로 익혀요" to Color(0xFF5B6B7A)),
    "부품" to ("부품 · 다른 글자 속에 들어가요" to Color(0xFF8A7A6A)),
    "상형" to ("상형자 · 모양을 본뜸" to Color(0xFF7A6A55)),
    "지사" to ("지사자 · 표시로 뜻을 가리킴" to Color(0xFF8A6D1F)),
    "회의" to ("회의자 · 뜻+뜻" to Hz.Mean),
    "형성" to ("형성자 · 뜻+소리" to Hz.Snd),
    "회의·형성" to ("회의 겸 형성 · 뜻도 소리도" to Color(0xFF7A4FA0)),
)

/** 훈독: '.' 뒤 오쿠리가나를 흐리게 괄호로 (웹 kunShow) */
fun kunShow(k: String): AnnotatedString = buildAnnotatedString {
    if (k.isEmpty()) { append("—"); return@buildAnnotatedString }
    k.split('・').forEachIndexed { i, s ->
        if (i > 0) append("・")
        if ('.' in s) {
            append(s.substringBefore('.'))
            withStyle(SpanStyle(color = Hz.Ink.copy(alpha = .55f))) { append("(${s.substringAfter('.')})") }
        } else append(s)
    }
}

/** 도감 상세: 종류·훈음·읽기·예시 단어·합성식·획순·해설·이 글자가 들어가는 합성 한자 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    c: String, repo: HanjaRepository, onOpen: (String) -> Unit, onBack: () -> Unit, onNewNote: (String) -> Unit = {},
    mode: String = "book", onOut: (String) -> Unit = {},
) {
    val game = (androidx.compose.ui.platform.LocalContext.current.applicationContext as com.hanjamerge.app.HanjaApp).game
    val gs by game.s.collectAsStateWithLifecycle()
    val owned = remember(gs?.owned) { gs?.owned?.toHashSet() ?: emptySet() }
    val data by repo.data.collectAsStateWithLifecycle()
    val kv by repo.kv.collectAsStateWithLifecycle()
    val d = data ?: return
    val x = d[c] ?: run { NotFound(c, onBack); return }
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var saving by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(Hz.Paper).statusBarsPadding()) {
        // 위: 뒤로
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Text("‹", fontSize = 30.sp, color = Hz.Ink)
            }
            if (mode == "new") Text(
                "새 한자 발견!", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(Hz.Seal).padding(horizontal = 10.dp, vertical = 3.dp),
            )
            Spacer(Modifier.weight(1f))
            if (c in owned) SaveButton(c, onClick = { saving = true })   // 📒 단어장에 담기
            Spacer(Modifier.width(8.dp))
        }
        if (saving) SaveSheet(c, x.ko, onDismiss = { saving = false }, onNew = { onNewNote(c) })
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, bottom = bottom + 24.dp),
        ) {
            val (tl, tc) = TYPE[if (x.base) (x.tt ?: "상형") else (x.t ?: "회의")] ?: ("합성 한자" to Hz.Ink2)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    tl, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White,
                    modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(tc).padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
            // 큰 글자 + 후리가나
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(x.furi, style = hzStyle(18, FontWeight.Medium), color = Hz.Ink)
                Text(x.c, style = hzStyle(92).copy(lineHeight = 100.sp), color = Hz.Ink)
            }
            ReadRow("한국어", AnnotatedString(x.ko), hz = false)
            ReadRow("音読み 음독", AnnotatedString(x.on.ifEmpty { "—" }))
            ReadRow("訓読み 훈독", kunShow(x.kun))

            d.exw[c]?.let { words ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .drawBehind {
                            drawRoundRect(
                                Hz.Dash, cornerRadius = CornerRadius(14.dp.toPx()),
                                style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))),
                            )
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text("이 글자가 들어간 단어", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Hz.Ink)
                    words.forEach { w ->
                        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp)) {
                            Text(w.word, style = hzStyle(16), color = Hz.Ink)
                            Spacer(Modifier.width(8.dp))
                            Text(w.reading, fontSize = 12.sp, color = Hz.Ink2)
                            Spacer(Modifier.width(8.dp))
                            Text(w.meaning, fontSize = 14.sp, color = Hz.Ink)
                        }
                    }
                }
            }

            if (!x.base && x.p != null) Formula(x, d, onOpen)

            val k = kv?.get(c)
            if (k != null) StrokeOrderFigure(x, k, d)
            else if (kv == null) Text("획순 그림을 불러오는 중…", fontSize = 12.sp, color = Hz.Ink2, modifier = Modifier.padding(vertical = 12.dp))

            // 기본 해설
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp).clip(RoundedCornerShape(14.dp)).background(Hz.WhyBg).padding(horizontal = 14.dp, vertical = 12.dp)) {
                val q = when {
                    x.tt == "통글자" -> "어떤 글자일까?"
                    x.tt == "부품" -> "어디에 쓰는 부품일까?"
                    x.base -> "어떤 모양을 본떴을까?"
                    else -> "왜 이 부수들이 들어갔을까?"
                }
                Text(q, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Hz.Seal)
                Spacer(Modifier.size(5.dp))
                Text(x.why, fontSize = 14.5.sp, lineHeight = 24.sp, color = Hz.Ink)
                if (x.base && !x.vr.isNullOrEmpty()) {
                    Text("부수로 쓰일 때: ${x.vr}", fontSize = 13.sp, color = Hz.Ink2, modifier = Modifier.padding(top = 8.dp))
                }
            }

            val uses = d.uses(c)
            if (uses.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Hz.UsesBg).padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text("이 글자가 들어가는 합성 한자 ${uses.size}자", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Hz.Bp)
                    Spacer(Modifier.size(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        uses.forEach { y ->
                            if (y.c !in owned) {   // 아직 못 만든 합성 한자는 ？ 로 (웹과 같음)
                                Text(hzText("？ = $c + ?"), fontSize = 13.sp, color = Hz.Ink2,
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = .4f)).padding(horizontal = 8.dp, vertical = 5.dp))
                                return@forEach
                            }
                            Row(
                                Modifier.clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = .7f))
                                    .clickable { onOpen(y.c) }.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(y.c, style = hzStyle(17), color = Hz.Ink)
                                Text(" ${y.ko}", fontSize = 12.sp, color = Hz.Ink2)
                            }
                        }
                    }
                }
            }
            // 아래 버튼: 보드·새 한자에서 왔으면 확인, 도감에서 왔으면 닫기 + 보드에 꺼내기
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (mode != "book" || c !in owned) Btn("확인", onBack, Modifier.weight(1f))
                else {
                    Btn("닫기", onBack, Modifier.weight(1f), primary = false)
                    Btn("보드에 꺼내기", { onOut(c) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ReadRow(label: String, value: AnnotatedString, hz: Boolean = true) {
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                val y = size.height - .5.dp.toPx()
                drawLine(Hz.Paper2, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            }
            .padding(horizontal = 4.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Hz.Ink2, modifier = Modifier.width(92.dp))
        if (hz) Text(value, style = hzStyle(16, FontWeight.Medium), color = Hz.Ink)
        else Text(value, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Hz.Ink)
    }
}

/** 합성식: 재료 두 장 (+ 뜻·소리 역할). 재료를 누르면 그 글자 상세로 */
@Composable
private fun Formula(x: HanjaChar, d: HanjaData, onOpen: (String) -> Unit) {
    val p = x.p ?: return
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        p.forEachIndexed { i, part ->
            if (i > 0) Text("+", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Hz.Ink2, modifier = Modifier.padding(horizontal = 8.dp))
            val isS = x.s == part
            val isM = x.s != null && !isS
            val border = when { isS -> Hz.Snd; isM -> Hz.Mean; else -> if (i == 0) Hz.Mean else Hz.PartAlt }
            val pc = d[part]
            Column(
                Modifier
                    .defaultMinSize(minWidth = 80.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Hz.Card)
                    .border(2.dp, border, RoundedCornerShape(12.dp))
                    .clickable(enabled = pc != null) { onOpen(part) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(part, style = hzStyle(32), color = Hz.Ink)
                Text(pc?.ko ?: "", fontSize = 11.sp, color = Hz.Ink2)
                if (isS) Text("소리 · ${pc?.eum ?: ""}→${x.eum}", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = Hz.Snd)
                else if (isM) Text("뜻", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = Hz.Mean)
            }
        }
    }
    x.v?.let { v ->
        if (v.size >= 2) Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontFamily = HanjaFont, fontWeight = FontWeight.Black, fontSize = 16.sp, color = Hz.Ink)) { append(v[0]) }
                append(" → ")
                withStyle(SpanStyle(fontFamily = HanjaFont, fontWeight = FontWeight.Black, fontSize = 16.sp, color = Hz.Ink)) { append(v[1]) }
                append(" 모양이 바뀌어 들어갔어요")
            },
            fontSize = 12.5.sp, color = Hz.Ink2, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun NotFound(c: String, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Hz.Paper).statusBarsPadding().padding(24.dp)) {
        Text("‹ 뒤로", fontSize = 16.sp, color = Hz.Ink, modifier = Modifier.clickable(onClick = onBack))
        Spacer(Modifier.size(24.dp))
        Text("'$c'는 아직 도감에 없어요.", fontSize = 15.sp, color = Hz.Ink)
    }
}
