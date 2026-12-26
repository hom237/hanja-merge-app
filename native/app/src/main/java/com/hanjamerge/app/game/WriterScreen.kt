package com.hanjamerge.app.game

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hanjamerge.app.HanjaApp
import com.hanjamerge.app.book.BookSearch
import com.hanjamerge.app.detail.StrokeOrderFigure
import com.hanjamerge.app.ink.InkMatch
import com.hanjamerge.app.ink.ModelOffer
import com.hanjamerge.app.ink.PadState
import com.hanjamerge.app.ink.WritePad
import com.hanjamerge.app.notes.hzText
import com.hanjamerge.app.ui.components.Btn
import com.hanjamerge.app.ui.components.Field
import com.hanjamerge.app.ui.components.PageTop
import com.hanjamerge.app.ui.components.hzStyle
import com.hanjamerge.app.ui.theme.Hz
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min

private val OkGreen = Color(0xFF2E7D4F)
private val Blue = Color(0xFF1F4F7A)

/** 상태 줄 (웹 #wStatus): kind = ph(안내) · ok(초록) · lock(🔒) */
private data class Status(val main: String, val kind: String = "ph", val fb: List<String> = emptyList())

/**
 * ＋ 한자 쓰기 (웹 openWriter): 가진 한자를 손으로 써서 보드에 꺼냄. 무슨 글자인가 = ML Kit 후보(없으면 획 비교),
 * 획수가 같고 모양이 맞으면 초록 도면 → 누르면 바로 꺼냄. 도면을 누르면 밑그림, 꾹 누르면 획순.
 * 아직 없는 한자를 쓰면 🔒 어떻게 만드는지 안내.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WriterScreen(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as HanjaApp
    val store = app.game
    val rules by store.rules.collectAsStateWithLifecycle()
    val save by store.s.collectAsStateWithLifecycle()
    val im by app.inkMatch.collectAsStateWithLifecycle()
    val kv by app.repo.kv.collectAsStateWithLifecycle()
    val r = rules; val s = save; val m = im
    if (r == null || s == null || m == null) {
        Column(Modifier.fillMaxSize().background(Hz.Paper).statusBarsPadding()) {
            PageTop("한자 쓰기", onBack)
            Text("손글씨 자료를 불러오는 중…", color = Hz.Ink2, modifier = Modifier.padding(20.dp))
        }
        return
    }
    val d = r.d
    val wl = remember(m) { WriterLogic(d, m) }
    val search = remember(d) { BookSearch(d) }
    val scope = rememberCoroutineScope()
    val pad = remember { PadState() }
    var guide by remember { mutableStateOf<String?>(null) }
    var okChar by remember { mutableStateOf<String?>(null) }
    var lockTop by remember { mutableStateOf<String?>(null) }
    var lockSet by remember { mutableStateOf<Set<String>>(emptySet()) }
    var order by remember { mutableStateOf(wl.baseOrder(s.owned)) }
    var conf by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(Status("한자를 쓰거나, 아래 도면을 골라 밑그림을 까세요")) }
    var q by remember { mutableStateOf("") }
    var qOn by remember { mutableStateOf(false) }
    var orderPop by remember { mutableStateOf<String?>(null) }
    var gen by remember { mutableStateOf(0) }
    var tick by remember { mutableStateOf(0) }   // 획을 다 그었을 때·되돌리기·지우기마다 +1 → 다시 판정
    var lockJob by remember { mutableStateOf<Job?>(null) }
    val owned = s.owned
    val ownSet = remember(owned) { owned.toHashSet() }

    fun pick(c: String) {
        store.requestAdd(c)
        store.pendingToast.value = "$c ${r.ko(c)} · ${r.furi(c)} 을(를) 꺼냈어요"
        onBack()
    }

    /** 한 획 쓸 때마다 (웹 update) */
    suspend fun update() {
        val my = ++gen
        val pts = pad.strokes.toList()
        val st = pad.forMatch()
        val g = guide
        val ml = if (pts.isNotEmpty()) app.recognizer.cands(pts, pad.sizePx.takeIf { it > 0 } ?: 600f) { d[it] != null } else null
        if (my != gen) return
        lockJob?.cancel()
        val res = withContext(Dispatchers.Default) {
            val rd = wl.read(st, owned, g)
            var lt: String? = null
            val ok = wl.judge(st, g, ml, rd, null, owned)
            val t0 = ml?.firstOrNull()
            if (ml != null && g == null && ok == null && t0 != null && t0 !in ownSet && m.has(t0) && abs(wl.strokes(t0) - st.size) <= 1) { lt = t0 }
            val ord = wl.order(st, g, ml, rd, emptySet(), owned)
            val cf = if (ml != null) ml.isNotEmpty() && ml[0] in ownSet else wl.confident(rd.lastRes, st.size)
            val fbOk = ok?.let { m.strokeFeedback(st, it) }
            Triple(rd, listOf(ok, lt), Triple(ord, cf, fbOk))
        }
        if (my != gen) return
        val (rd, ol, rest) = res
        val (ord, cf, fbOk) = rest
        okChar = ol[0]; lockTop = ol[1]; lockSet = emptySet(); order = ord; conf = cf
        val n = st.size
        fun fbOf(c: String) = m.strokeFeedback(st, c)
        status = when {
            g == null && lockTop != null -> Status("🔒 ${lockTop} ${r.ko(lockTop!!)}", "lock", listOf(r.lockInfo(lockTop!!, s)))
            okChar != null -> { app.haptic.light(); Status("✓ 잘 썼어요! $okChar ${r.ko(okChar!!)} · 초록 도면을 누르면 바로 추가돼요", "ok", listOfNotNull(fbOk)) }
            g != null -> {
                val need = wl.strokes(g)
                if (n >= need && n > 0) {
                    val look = ml?.firstOrNull()?.takeIf { it != g }
                    Status("모양이 조금 달라요 · 지우고 다시 써 보세요", fb = listOfNotNull(look?.let { "${it}처럼 보여요" }, fbOf(g)))
                } else Status("밑그림을 따라 써 보세요 · $n/${need}획")
            }
            n == 0 -> Status("한자를 쓰거나, 아래 도면을 골라 밑그림을 까세요")
            ml != null -> {
                val own = ml.filter { it in ownSet }
                when {
                    own.isEmpty() -> Status("아직 비슷한 도면이 없어요 · 계속 쓰거나 도면을 골라 보세요")
                    own[0] != ml[0] -> Status("계속 써 보세요 · 지금은 ${own.take(4).joinToString(" ")} 중 하나 같아요")
                    else -> Status("혹시 ${own[0]} ${r.ko(own[0])}? 도면을 탭해 따라 써 보세요", fb = listOfNotNull(fbOf(own[0])?.let { "${own[0]}: $it" }))
                }
            }
            else -> {
                val top = rd.lastRes.firstOrNull()
                when {
                    top == null -> Status("비슷한 도면이 없어요 · 계속 써 보세요")
                    !cf -> Status(if (top.d > 0.15) "아직 비슷한 도면이 없어요 · 계속 쓰거나 도면을 골라 보세요" else "계속 써 보세요 · 지금은 ${rd.lastRes.take(4).joinToString(" ") { it.c }} 중 하나 같아요")
                    else -> Status("혹시 ${top.c} ${r.ko(top.c)}? 도면을 탭해 따라 써 보세요", fb = listOfNotNull(fbOf(top.c)?.let { "${top.c}: $it" }))
                }
            }
        }
        // ML Kit 이 없으면: 아직 없는 한자인지는 손을 멈춘 뒤에 천천히 (웹 lockScan)
        if (ml == null && g == null && n > 0) lockJob = scope.launch {
            delay(300)
            val t = withContext(Dispatchers.Default) { wl.lockScan(st, rd, ownSet) } ?: return@launch
            if (my != gen || !isActive) return@launch
            lockTop = t; okChar = null
            status = Status("🔒 $t ${r.ko(t)}", "lock", listOf(r.lockInfo(t, s)))
        }
    }

    LaunchedEffect(Unit) {
        snapshotFlow { tick to guide }.collectLatest { delay(120); update() }
    }

    fun setGuide(c: String?) { pad.clear(); guide = c; tick++ }

    val sw = LocalConfiguration.current.screenWidthDp
    val padSize = min(sw - 60, 280).dp

    Column(Modifier.fillMaxSize().background(Hz.Paper).statusBarsPadding().navigationBarsPadding().imePadding()) {
        PageTop("한자 쓰기", onBack)
        if (!qOn) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            ModelOffer(app.recognizer, padSize)
            WritePad(pad, padSize, guide?.let { wl.strokes(it) } ?: 0, guide = guide, onStroke = { tick++ })
            guide?.let { g ->
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(hzText("도면: $g ${r.ko(g)} · 따라 써 보세요"), fontSize = 13.sp, color = Blue)
                    Spacer(Modifier.width(6.dp))
                    SmallBtn("바로 꺼내기") { pick(g) }
                    Spacer(Modifier.width(4.dp))
                    SmallBtn("끄기") { setGuide(null) }
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).height(64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    hzText(status.main), fontSize = 13.5.sp, textAlign = TextAlign.Center, lineHeight = 20.sp,
                    fontWeight = if (status.kind == "ph") FontWeight.Normal else FontWeight.Bold,
                    color = when (status.kind) { "ok" -> OkGreen; "lock" -> Hz.Seal; else -> Hz.Ink2 },
                )
                status.fb.forEach { Text(hzText(it), fontSize = 12.sp, color = Hz.Ink2, textAlign = TextAlign.Center, lineHeight = 17.sp) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallBtn("↶ 되돌리기") { pad.undo(); tick++ }
                SmallBtn("지우기") { pad.clear(); tick++ }
            }
        }

        // 📐 내 도면
        val sr = remember(q, owned) { if (q.isBlank()) null else search.search(q) }
        val flat = sr != null || guide != null || pad.strokes.isNotEmpty()
        val sort = s.bpSort.takeIf { it in listOf("rad", "str", "new") } ?: "rad"
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("📐 내 도면", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Hz.Ink)
            Spacer(Modifier.width(8.dp))
            val hint = when {
                sr != null -> "찾은 도면 ${(sr.main + sr.sub).count { it in ownSet }}개"
                okChar != null -> "초록 도면을 누르면 바로 추가돼요"
                guide != null -> "같은 도면을 다시 누르면 꺼져요"
                pad.strokes.isNotEmpty() -> "쓴 모양과 비슷한 순서 · 꾹 누르면 획순"
                sort == "rad" -> "부수를 누르면 접혀요 · 꾹 누르면 획순"
                else -> "${owned.size}개 · 탭하면 밑그림 · 꾹 누르면 획순"
            }
            Text(hint, fontSize = 11.sp, color = Hz.Ink2, maxLines = 1, modifier = Modifier.weight(1f))
            SmallBtn(if (qOn) "✕ 검색 끄기" else "🔍") { qOn = !qOn; if (!qOn) q = "" }
        }
        if (!flat && !qOn) Row(Modifier.padding(start = 16.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("rad" to "부수별", "str" to "획수", "new" to "최근").forEach { (k, t) ->
                val on = k == sort
                Text(t, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else Hz.Ink2,
                    modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(if (on) Hz.Ink else Color(0xFFE9DCC2)).clickable { store.update { it.copy(bpSort = k) } }.padding(horizontal = 11.dp, vertical = 5.dp))
            }
        }
        if (qOn) Field(q, { q = it }, "한자 · 뜻 · 음 · ひらがな로 찾기", Modifier.padding(horizontal = 16.dp, vertical = 4.dp), leading = "🔍")

        val rec = if (sr == null && guide == null && pad.strokes.isNotEmpty() && lockTop == null && conf) order.firstOrNull() else null
        val grid = rememberLazyGridState()
        LaunchedEffect(order, q, guide) { grid.scrollToItem(0) }
        val card: @Composable (String) -> Unit = { c ->
            BpCard(c, wl.strokes(c), if (c in lockSet) r.lockShort(c, s) else r.ko(c), lock = c in lockSet, sel = c == guide, rec = c == rec, ok = c == okChar,
                onClick = {
                    when {
                        c in lockSet -> { app.haptic.light() }
                        c == okChar -> pick(c)
                        guide == c -> setGuide(null)
                        else -> { if (qOn) { qOn = false; q = "" }; setGuide(c) }
                    }
                },
                onLong = { app.haptic.medium(); orderPop = c })
        }
        LazyVerticalGrid(GridCells.Adaptive(64.dp), Modifier.fillMaxWidth().weight(1f), state = grid,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when {
                sr != null -> {
                    val L = (sr.main + sr.sub).distinct().filter { it in ownSet }
                    if (L.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                        val miss = (sr.main + sr.sub).count { it !in ownSet }
                        Text("'${q.trim()}'에 맞는 도면이 없어요" + (if (miss > 0) "\n아직 못 만든 한자 ${miss}자 · 도감에서 뜻을 볼 수 있어요" else ""),
                            fontSize = 13.sp, color = Hz.Ink2, textAlign = TextAlign.Center, modifier = Modifier.padding(20.dp))
                    }
                    items(L, key = { it }) { card(it) }
                }
                flat -> items(order, key = { it }) { card(it) }
                else -> {
                    val G = wl.groups(sort, owned)
                    if (G.none { it.head != null }) items(G[0].items, key = { it }) { card(it) }
                    else G.forEach { g ->
                        val folded = g.key in s.bpFold
                        item(key = "h" + g.key, span = { GridItemSpan(maxLineSpan) }) {
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                store.update { it.copy(bpFold = if (folded) it.bpFold - g.key else it.bpFold + g.key) }
                            }.padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (folded) "▶" else "▼", fontSize = 10.sp, color = Hz.Ink2)
                                Spacer(Modifier.width(6.dp))
                                if (g.r != null) Text(g.r, style = hzStyle(17), color = Hz.Ink)
                                if (g.v != null) Text(" ${g.v}", style = hzStyle(14), color = Hz.Ink2)
                                Text(if (g.r != null) " ${g.head}" else g.head ?: "", fontSize = 13.sp, fontWeight = if (g.r == null) FontWeight.ExtraBold else FontWeight.Normal, color = Hz.Ink)
                                Spacer(Modifier.width(6.dp))
                                Text("${g.items.size}", fontSize = 11.sp, color = Hz.Ink2)
                            }
                        }
                        if (!folded) items(g.items, key = { g.key + it }) { card(it) }
                    }
                }
            }
        }
    }

    orderPop?.let { c ->
        val x = d[c]; val k = kv?.get(c)
        if (x == null || k == null) { orderPop = null; return@let }
        GameDialog("$c ${r.ko(c)} · ${k.s.size}획", { orderPop = null }) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { StrokeOrderFigure(x, k, d) }
            Btn("📐 이 도면으로 쓰기", { orderPop = null; setGuide(c) }, Modifier.fillMaxWidth().padding(top = 10.dp))
        }
    }
}

@Composable
private fun SmallBtn(t: String, onClick: () -> Unit) =
    Text(t, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Hz.Ink,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFFE9DCC2)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp))

/** 도면 카드 (웹 .bpc): 획수 · 한자 · 훈음. rec = 추천(파란 테), ok = 잘 쓴 글씨(초록), sel = 밑그림 중, lock = 🔒 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BpCard(c: String, n: Int, sub: String, lock: Boolean, sel: Boolean, rec: Boolean, ok: Boolean, onClick: () -> Unit, onLong: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val bg = when { ok -> Color(0xFFE2F3E7); sel -> Color(0xFFE3EBF3); lock -> Color(0xFFF3E3DE); else -> Hz.Card }
    val bd = when { ok -> OkGreen; sel || rec -> Blue; else -> Color.Transparent }
    Box(
        Modifier.widthIn(min = 60.dp).height(74.dp).clip(shape).background(bg).border(2.dp, bd, shape)
            .combinedClickable(onClick = onClick, onLongClick = if (lock) null else onLong),
    ) {
        if (n > 0) Text("$n", fontSize = 9.5.sp, color = Hz.Ink2, modifier = Modifier.align(Alignment.TopStart).padding(start = 5.dp, top = 2.dp))
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(c, style = hzStyle(30), color = if (lock) Hz.Seal else Hz.Ink)
            Text(sub, fontSize = 10.sp, color = Hz.Ink2, maxLines = 1)
        }
    }
}
