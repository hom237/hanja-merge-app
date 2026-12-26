package com.hanjamerge.app.notes

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hanjamerge.app.data.HanjaData
import com.hanjamerge.app.detail.kunShow
import com.hanjamerge.app.srs.Pools
import com.hanjamerge.app.srs.Srs
import com.hanjamerge.app.ui.components.Btn
import com.hanjamerge.app.ui.components.IconBtn
import com.hanjamerge.app.ui.components.PageTop
import com.hanjamerge.app.ui.components.hzStyle
import com.hanjamerge.app.ui.theme.Hz

/**
 * 단어장 하나 (웹 openNote): 항상 📋 목록부터, 위 탭으로 🃏 맞히기 · ✍️ 써 보기.
 * 시험 중엔 탭·‹ 를 숨기고 ✕(와 휴대폰 뒤로가기)로 이 단어장 목록으로 돌아감.
 */
@Composable
fun NoteScreen(
    id: String,
    onBack: () -> Unit,
    onOpenChar: (String) -> Unit,
    onSettings: () -> Unit,
    onPick: () -> Unit,
    vm: NotesViewModel = viewModel(),
) {
    val data by vm.data.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val srs by vm.srs.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    vm.newUse.collectAsStateWithLifecycle().value
    val d = data ?: return
    val n = notes?.firstOrNull { it.id == id } ?: return
    var mode by rememberSaveable { mutableStateOf("list") }
    val testing = mode != "list"
    BackHandler(enabled = testing) { mode = "list" }
    val badge = remember(n, srs, now) { vm.pools(n, "f", now).total to vm.pools(n, "w", now).total }

    Page {
        PageTop(n.name, if (testing) null else onBack, sub = "${n.cs.size}자") {
            if (!testing) IconBtn("⚙", onSettings, size = 22)
            else IconBtn("✕", { mode = "list" }, size = 20)
        }
        if (!testing) ModeTabs(mode, badge, { mode = it }, Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp))
        when {
            mode == "list" -> Box(Modifier.weight(1f)) {
                ListMode(d, n, vm, now, onOpenChar)
                // ＋ 한자 더 담기 (오른쪽 아래 떠 있는 버튼)
                Box(
                    Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(18.dp)
                        .size(56.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(Hz.Seal).clickable(onClick = onPick),
                    contentAlignment = Alignment.Center,
                ) { Text("＋", fontSize = 28.sp, color = Color.White) }
            }
            n.cs.isEmpty() -> Empty("아직 담은 한자가 없어요.\n목록의 ＋로 담거나, 도감 상세 오른쪽 위 📒를 눌러 보세요.")
            mode == "write" -> WriteMode(d, n, vm, onList = { mode = "list" })
            else -> FlipMode(d, n, vm, onList = { mode = "list" })
        }
    }
}

// ── 📋 목록: 잘 모르는 글자가 위로 (웹 listMode·srSort·srTag) ─────────
@Composable
private fun ListMode(d: HanjaData, n: Note, vm: NotesViewModel, now: Long, onOpenChar: (String) -> Unit) {
    val srs by vm.srs.collectAsStateWithLifecycle()
    if (n.cs.isEmpty()) {
        Empty("아직 담은 한자가 없어요.\n오른쪽 아래 ＋로 담거나, 도감 상세 오른쪽 위 📒를 눌러 보세요.", Modifier.padding(horizontal = 14.dp))
        return
    }
    val cs = remember(n.cs, srs, now) { vm.weakFirst(n.cs, now) }
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = bottom + 90.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(cs, key = { it }) { c ->
            val x = d[c] ?: return@items
            NoteCard(x, { onOpenChar(c) }, tag = Srs.tag(srs.all(c), now))
        }
    }
}

// ── 🃏 가리고 맞히기 (웹 flipMode): 위 숫자 = 새·학습 중·복습 → 정답 보기 → 다시/어려움/괜찮음/쉬움 ──
private data class Cur(val c: String, val k: Char, val pools: Pools?)

@Composable
private fun FlipMode(d: HanjaData, n: Note, vm: NotesViewModel, onList: () -> Unit) {
    var deck by remember { mutableStateOf<List<String>?>(null) }   // 약한 글자 연습
    var i by remember { mutableIntStateOf(0) }
    var answered by remember { mutableIntStateOf(0) }
    var again by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }   // 채점할 때마다 다음 카드 고르기

    val cur: Cur? = remember(deck, i, tick) {
        val now = System.currentTimeMillis()
        val dk = deck
        if (dk != null) dk.getOrNull(i)?.let { Cur(it, 'p', null) }
        else {
            val s = vm.srs.value
            val r = Srs.pick(vm.pools(n, "f", now), { s.get(it, "f") }, now)
            r.c?.let { Cur(it, r.k!!, r.pools) }
        }
    }
    if (cur == null) {
        DoneBox(n, vm, answered, again, practice = deck != null, onList = onList, onPractice = {
            val now = System.currentTimeMillis(); val s = vm.srs.value
            deck = n.cs.sortedBy { Srs.pow(s.get(it, "f"), now) ?: 0.0 }
            i = 0; answered = 0; again = 0; open = false; tick++
        })
        return
    }
    val x = d[cur.c] ?: return
    val flip = remember(cur.c, tick) { Animatable(0f) }
    LaunchedEffect(open, cur.c, tick) { if (open) flip.animateTo(1f, tween(320)) else flip.snapTo(0f) }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        // 위 숫자 줄: 파랑 새 글자 · 빨강 학습 중 · 초록 복습 (지금 카드가 속한 쪽에 밑줄)
        Row(Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val dk = deck
            if (dk != null) Text("연습 ${i + 1} / ${dk.size}", fontSize = 13.5.sp, color = Hz.Ink2, fontWeight = FontWeight.Bold)
            else cur.pools?.let { P ->
                listOf(Triple(P.nw.size, Nc.NewBlue, 'n'), Triple(P.lrn.size, Nc.LrnRed, 'l'), Triple(P.rev.size, Nc.RevGreen, 'r')).forEach { (v, col, k) ->
                    Text("$v", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = col, textDecoration = if (k == cur.k) TextDecoration.Underline else null)
                }
            }
        }
        // 카드 (누르면 뒤집힘)
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
        ) {
            Box(
                Modifier.fillMaxWidth().defaultMinSize(minHeight = 240.dp)
                    .graphicsLayer { rotationY = if (flip.value < .5f) flip.value * 180f else (flip.value - 1f) * 180f; cameraDistance = 12 * density }
                    .paperCard(20, shadow = 3)
                    .clickable { if (!open) open = true }
                    .padding(14.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (flip.value < .5f) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(x.c, style = hzStyle(110).copy(lineHeight = 126.sp), color = Hz.Ink)
                    Text("뜻과 읽기를 떠올려 보고 눌러서 뒤집어요", fontSize = 12.5.sp, color = Hz.Ink2, modifier = Modifier.padding(top = 6.dp))
                } else Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(x.c, style = hzStyle(64).copy(lineHeight = 74.sp), color = Hz.Ink)
                    HorizontalDivider(Modifier.fillMaxWidth(.68f).padding(top = 6.dp, bottom = 12.dp), thickness = 1.5.dp, color = Hz.Paper2)
                    Text(x.ko, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Hz.Ink)
                    Column(Modifier.padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (x.on.isNotEmpty()) ReadLine("음독", x.on)
                        if (x.kun.isNotEmpty()) ReadLine("훈독", kunShow(x.kun).text)
                    }
                }
            }
        }
        // 아래: 정답 보기 → 네 버튼 (버튼 위 = 다음에 나올 때)
        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 14.dp, bottom = 12.dp)) {
            if (!open) Box(
                Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(14.dp)).background(Hz.Bp).clickable { open = true },
                contentAlignment = Alignment.Center,
            ) { Text("정답 보기", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White) }
            else Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val now = System.currentTimeMillis()
                val o = vm.srs.value.get(cur.c, "f")
                Srs.GRADES.forEach { (g, l) ->
                    val (bg, fg) = when (g) { 1 -> Nc.AgainBg to Nc.AgainFg; 2 -> Nc.HardBg to Nc.HardFg; 3 -> Nc.GoodBg to Nc.GoodFg; else -> Nc.EasyBg to Nc.EasyFg }
                    Column(
                        Modifier.weight(1f).height(58.dp).clip(RoundedCornerShape(14.dp)).background(bg).clickable {
                            vm.store.grade(n, cur.c, "f", g)
                            answered++; if (g == 1) again++
                            if (deck != null) i++
                            open = false; tick++
                            vm.refreshNow()
                        },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Text(Srs.ivText(o, g, now), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = fg.copy(alpha = .8f))
                        Text(l, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = fg)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadLine(label: String, v: String) = Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
    Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Hz.Ink2, modifier = Modifier.padding(end = 8.dp))
    Text(v, style = hzStyle(16, FontWeight.Medium).copy(lineHeight = 26.sp), color = Hz.Ink, textAlign = TextAlign.Center)
}

/** 오늘 볼 카드를 다 봤을 때 / 연습이 끝났을 때 (웹 srEnd) */
@Composable
internal fun DoneBox(n: Note, vm: NotesViewModel, answered: Int, again: Int, practice: Boolean, onList: () -> Unit, onPractice: () -> Unit, m: String = "f") {
    val now = System.currentTimeMillis()
    val s = vm.srs.value
    val info = Srs.info(n.cs, { s.get(it, m) }, n.newDay, now)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
        Column(
            Modifier.fillMaxWidth().padding(top = 44.dp).paperCard(20, shadow = 3).padding(start = 16.dp, end = 16.dp, top = 26.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(if (answered > 0) "🎉" else "✓", fontSize = 44.sp, fontWeight = FontWeight.Black, color = Hz.Ink)
            Text(if (practice) "연습을 마쳤어요" else "오늘 볼 카드는 다 봤어요!", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Hz.Ink, modifier = Modifier.padding(top = 6.dp))
            if (answered > 0) Text("이번에 ${answered}번 답했어요" + if (again > 0) " · 다시 ${again}번" else "", fontSize = 14.sp, color = Hz.Ink2, modifier = Modifier.padding(top = 2.dp))
            if (info.isNotEmpty()) Text(info.joinToString("\n"), fontSize = 13.sp, color = Hz.Ink2, textAlign = TextAlign.Center, lineHeight = 21.sp, modifier = Modifier.padding(top = 12.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("목록으로", onList, Modifier.weight(1f), primary = false)
            Btn("약한 글자 연습", onPractice, Modifier.weight(1f))
        }
        Text("연습은 복습 일정을 앞당기지 않아요 · 틀린 글자는 다시 익히기에 들어가요", fontSize = 12.sp, color = Hz.Ink2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        Spacer(Modifier.height(24.dp))
    }
}
