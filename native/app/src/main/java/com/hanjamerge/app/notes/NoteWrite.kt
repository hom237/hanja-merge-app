package com.hanjamerge.app.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hanjamerge.app.data.HanjaData
import com.hanjamerge.app.detail.StrokeOrderFigure
import com.hanjamerge.app.detail.kunShow
import com.hanjamerge.app.ink.InkPoint
import com.hanjamerge.app.ink.ModelOffer
import com.hanjamerge.app.ink.PadState
import com.hanjamerge.app.ink.WritePad
import com.hanjamerge.app.srs.Pools
import com.hanjamerge.app.srs.Srs
import com.hanjamerge.app.ui.components.Btn
import com.hanjamerge.app.ui.theme.HanjaFont
import com.hanjamerge.app.ui.theme.Hz
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 한자(CJK)만 한자 글꼴로 — 채점 안내 문장 속 「明처럼 보여요」 같은 글자 */
fun hzText(s: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < s.length) {
        val cp = s.codePointAt(i); val n = Character.charCount(cp)
        val ch = s.substring(i, i + n)
        val sc = Character.UnicodeScript.of(cp)
        if (sc == Character.UnicodeScript.HAN) withStyle(SpanStyle(fontFamily = HanjaFont, fontWeight = FontWeight.Black)) { append(ch) } else append(ch)
        i += n
    }
}

/** 채점 결과 (한 카드) */
private data class Res(
    val ok: Boolean, val shown: Boolean, val kind: String, val msgs: List<String>,
    val rv: String, val inkT: Long?,
)

/**
 * ✍️ 써 보기 (웹 writeMode): 훈음·읽기·획수만 보고 손글씨 → 「제출하기」로 채점(제출 뒤엔 칸 잠김).
 * 맞음 = 괜찮음 · 획순만 틀림 = 어려움 · 모양 틀림·정답 보기 = 다시 (처음 낸 답으로만 복습 계산).
 * 무슨 글자인가 = ML Kit 후보(없으면 옛 획 비교) · 획수·획순·방향·부품 자리 = InkMatch.diagWrite
 */
@Composable
internal fun WriteMode(d: HanjaData, n: Note, vm: NotesViewModel, onList: () -> Unit) {
    val match by vm.inkMatch.collectAsStateWithLifecycle()
    val kv by vm.kv.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var deck by remember { mutableStateOf<List<String>?>(null) }
    var i by remember { mutableIntStateOf(0) }
    var answered by remember { mutableIntStateOf(0) }
    var again by remember { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }

    val cur: Triple<String, Char, Pools?>? = remember(deck, i, tick) {
        val now = System.currentTimeMillis()
        val dk = deck
        if (dk != null) dk.getOrNull(i)?.let { Triple(it, 'p', null) }
        else {
            val s = vm.srs.value
            val r = Srs.pick(vm.pools(n, "w", now), { s.get(it, "w") }, now)
            r.c?.let { Triple(it, r.k!!, r.pools) }
        }
    }
    if (cur == null) {
        DoneBox(n, vm, answered, again, practice = deck != null, onList = onList, m = "w", onPractice = {
            val now = System.currentTimeMillis(); val s = vm.srs.value
            deck = n.cs.sortedBy { Srs.pow(s.get(it, "w"), now) ?: 0.0 }
            i = 0; answered = 0; again = 0; tick++
        })
        return
    }
    val (c, k, P) = cur
    val x = d[c] ?: return
    val m = match
    val need = m?.strokes(c) ?: 0
    val pad = remember(c, tick) { PadState() }
    var res by remember(c, tick) { mutableStateOf<Res?>(null) }
    var graded by remember(c, tick) { mutableStateOf(false) }
    var judging by remember(c, tick) { mutableStateOf(false) }
    var fixed by remember(c, tick) { mutableStateOf(false) }

    fun gradeOnce(gg: Int): String {
        if (graded) return res?.rv ?: ""
        graded = true
        val now = System.currentTimeMillis()
        val o0 = vm.srs.value.get(c, "w")
        val prac = o0 != null && o0.q == 2 && o0.d > now && gg > 1
        val o = vm.store.grade(n, c, "w", gg, now)
        answered++; if (gg == 1) again++
        vm.refreshNow()
        return if (prac) "연습이라 복습 일정은 그대로예요" else "${Srs.whenText(o?.d ?: now, now)} 다시 나와요"
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val padSize = min(maxWidth - 90.dp, 240.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            // 위 숫자 줄
            Row(Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val dk = deck
                if (dk != null) Text("연습 ${i + 1} / ${dk.size}", fontSize = 13.5.sp, color = Hz.Ink2, fontWeight = FontWeight.Bold)
                else P?.let { p ->
                    listOf(Triple(p.nw.size, Nc.NewBlue, 'n'), Triple(p.lrn.size, Nc.LrnRed, 'l'), Triple(p.rev.size, Nc.RevGreen, 'r')).forEach { (v, col, kk) ->
                        Text("$v", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = col, textDecoration = if (kk == k) TextDecoration.Underline else null)
                    }
                }
            }
            // 문제: 훈음 · 읽기 · 획수
            Text(x.ko, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Hz.Ink)
            Text(
                "音 ${x.on.ifEmpty { "—" }} · 訓 ${kunShow(x.kun).text}" + if (need > 0) " · ${need}획" else "",
                fontSize = 12.5.sp, color = Hz.Ink2, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
            )
            ModelOffer(vm.recognizer, padSize)
            WritePad(pad, padSize, need, enabled = res == null && !judging)
            Spacer(Modifier.height(10.dp))

            val r = res
            if (r == null) {
                // 도구: 되돌리기 · 지우기 · 정답 보기 + 제출하기
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Tool("↶ 되돌리기") { pad.undo() }
                    Tool("지우기") { pad.clear() }
                    Tool("정답 보기") {   // 정답 보기를 누르면 틀린 것으로 셈 (기록은 안 남김)
                        val rv = gradeOnce(1)
                        res = Res(false, true, "shape", emptyList(), rv, null)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Btn(
                    if (judging) "채점하는 중…" else if (m == null) "획 데이터를 읽는 중…" else "제출하기",
                    enabled = pad.strokes.isNotEmpty() && !judging && m != null,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val mm = m ?: return@Btn
                        val pts: List<List<InkPoint>> = pad.strokes.toList()
                        val st = pad.forMatch()
                        judging = true
                        scope.launch {
                            val ml = vm.recognizer.cands(pts, pad.sizePx.takeIf { it > 0 } ?: 600f) { d[it] != null }
                            val owned = vm.game.s.value?.owned ?: n.cs   // 옛 방식 후보 = 가진 한자 (웹과 같음)
                            val (j, g) = withContext(Dispatchers.Default) {
                                val j = mm.judge(st, c, ml, owned)
                                j to mm.diagWrite(st, c, j.ok, j.ml, j.by == "ml" && !j.ok, owned)
                            }
                            val ok = g.kind == "ok"
                            val inkT = vm.inkLog.add(c, pts, g.kind, j.by, j.ml)
                            val rv = gradeOnce(if (ok) 3 else if (g.kind == "order") 2 else 1)
                            if (ok) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            res = Res(ok, false, g.kind, g.msgs, rv, inkT)
                            judging = false
                        }
                    },
                )
            } else {
                val head = when {
                    r.ok -> "✓ 맞았어요! $c"
                    r.shown -> "✗ 정답을 봤어요 · 틀린 것으로 칠게요"
                    r.kind == "order" -> "✗ 모양은 맞는데 획순이 틀렸어요"
                    else -> "✗ 모양이 달라요"
                }
                Text(hzText(head), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = if (r.ok) Nc.GoodFg else Hz.Seal, textAlign = TextAlign.Center)
                r.msgs.forEach { Text(hzText(it), fontSize = 13.5.sp, color = Hz.Ink2, textAlign = TextAlign.Center, lineHeight = 22.sp) }
                Text("🗓 ${r.rv}", fontSize = 12.5.sp, color = Hz.Ink2, modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
                r.inkT?.let { t ->
                    Text(
                        if (fixed) "채점 오류로 기록했어요 · 고마워요" else if (r.ok) "사실 틀리게 썼어요" else "맞게 쓴 것 같아요",
                        fontSize = 12.5.sp, color = Hz.Ink2, textDecoration = if (fixed) null else TextDecoration.Underline,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !fixed) { vm.inkLog.mark(t); fixed = true }.padding(6.dp),
                    )
                }
                if (!r.ok) kv?.get(c)?.let { StrokeOrderFigure(x, it, d) }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!r.ok) Btn("다시 써 보기", { res = null; fixed = false; pad.clear() }, Modifier.weight(1f), primary = false)
                    Btn("다음 ›", { if (deck != null) i++; tick++ }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Tool(label: String, onClick: () -> Unit) =
    Box(
        Modifier.clip(RoundedCornerShape(12.dp)).background(Hz.SortBg).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Hz.Ink) }
