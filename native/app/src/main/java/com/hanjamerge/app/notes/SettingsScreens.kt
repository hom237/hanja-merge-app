package com.hanjamerge.app.notes

import com.hanjamerge.app.ink.Recognizer
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.activity.compose.BackHandler
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hanjamerge.app.srs.Srs
import com.hanjamerge.app.ui.components.Btn
import com.hanjamerge.app.ui.components.Field
import com.hanjamerge.app.ui.components.PageTop
import com.hanjamerge.app.ui.components.rememberToast
import com.hanjamerge.app.ui.theme.Hz

// ── ⚙️ 단어장 설정 (웹 noteSettings): 학습률 · 이름 · 하루 새 글자 · 한자 빼기 · 단어장 삭제 ──
@Composable
fun NoteSettingsScreen(id: String, onBack: () -> Unit, onEdit: () -> Unit, onDeleted: () -> Unit, vm: NotesViewModel = viewModel()) {
    val notes by vm.notes.collectAsStateWithLifecycle()
    val srs by vm.srs.collectAsStateWithLifecycle()
    val toast = rememberToast()
    val n = notes?.firstOrNull { it.id == id } ?: return
    var name by remember(id) { mutableStateOf(n.name) }
    var armed by remember { mutableStateOf(false) }
    val rename = {
        val v = name.trim()
        if (v.isNotEmpty()) { vm.store.save(n.copy(name = v)); toast("이름을 바꿨어요"); onBack() }
    }
    Page {
        PageTop("단어장 설정", onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 40.dp).navigationBarsPadding()) {
            if (n.cs.isNotEmpty()) StatBox(Srs.stat(n.cs, { srs.get(it, "f") }, { srs.get(it, "w") }))
            SetLabel("이름")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Field(name, { name = it.take(20) }, "단어장 이름", Modifier.weight(1f), onDone = rename)
                Btn("저장", rename)
            }
            SetLabel("하루 새 글자")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(10, 20, 30, 0).forEach { v ->
                    val on = Srs.limit(n.newDay) == (if (v == 0) Int.MAX_VALUE else v)
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) Hz.Bp else Nc.NewDayBg)
                            .clickable { vm.store.save(n.copy(newDay = v)) }.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(if (v == 0) "제한 없음" else "${v}자", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = if (on) Color.White else Hz.Ink) }
                }
            }
            Spacer(Modifier.height(10.dp))
            SetRow("✏️", "한자 빼기", "목록에서 누른 한자를 단어장에서 빼요", onClick = onEdit)
            SetRow(
                "🗑", "단어장 삭제", if (armed) "한 번 더 누르면 지워져요" else "단어장만 지워져요 · 모은 한자는 그대로", warn = armed,
                onClick = {
                    if (!armed) armed = true
                    else { vm.store.delete(n.id); toast("📒 ${n.name}을(를) 지웠어요"); onDeleted() }
                },
            )
            InkSettings(vm)
        }
    }
}

@Composable
private fun SetLabel(t: String) = Text(t, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = Hz.Ink2, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))

@Composable
private fun SetRow(icon: String, title: String, sub: String, warn: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).paperCard(12), contentAlignment = Alignment.Center) { Text(icon, fontSize = 20.sp) }
        Column(Modifier.padding(start = 14.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = if (warn) Hz.Seal else Hz.Ink)
            Text(sub, fontSize = 12.sp, color = if (warn) Hz.Seal else Hz.Ink2)
        }
    }
}

/** 학습률: 맞히기 4색 막대(모름·어려움·쉬움·완전쉬움) + 써 보기 아는 글자 비율 (웹 srStatHTML) */
@Composable
private fun StatBox(st: Srs.Stat) {
    SetLabel("학습률")
    Column(Modifier.fillMaxWidth().paperCard(14).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text("🃏 맞히기", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Hz.Ink, modifier = Modifier.weight(1f))
            Text("${st.flipPct}%", fontSize = 21.sp, fontWeight = FontWeight.Black, color = Hz.Ink)
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 7.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(Nc.BarBg), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            st.levels.forEachIndexed { j, v -> if (v > 0) Box(Modifier.weight(v.toFloat()).fillMaxSize().background(Nc.Stat[j].second)) }
        }
        Nc.Stat.chunked(2).forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 1.5.dp)) {
                row.forEachIndexed { k, (l, col) ->
                    val j = r * 2 + k
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(col))
                        Text(" $l ${st.levels[j]}자 · ${Srs.pct(st.levels[j], st.total)}%", fontSize = 12.sp, color = Hz.Ink2)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.Bottom) {
            Text("✍️ 써 보기", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Hz.Ink, modifier = Modifier.weight(1f))
            Text("${st.writePct}%", fontSize = 21.sp, fontWeight = FontWeight.Black, color = Hz.Ink)
        }
        Text("아는 글자 ${st.writeKnown} / ${st.total}자", fontSize = 12.5.sp, color = Hz.Ink2, modifier = Modifier.padding(top = 2.dp))
    }
}

// ── ✏️ 한자 빼기 (갤러리처럼, 웹 editMode) ─────────────────────
// 탭 = 하나 고르기 · 꾹 누른 채 끌기 = 시작 카드부터 지금 카드까지 한꺼번에 고르기/풀기 · 화면 끝에 가면 저절로 넘어감
@Composable
fun EditCharsScreen(id: String, onDone: () -> Unit, vm: NotesViewModel = viewModel()) {
    val data by vm.data.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val toast = rememberToast()
    val haptic = LocalHapticFeedback.current
    val d = data ?: return
    val n = notes?.firstOrNull { it.id == id } ?: return
    val sel = remember { mutableStateListOf<String>() }
    val grid = rememberLazyGridState()
    var dragging by remember { mutableStateOf(false) }
    var lastPos by remember { mutableStateOf(Offset.Zero) }
    var gridH by remember { mutableStateOf(0) }
    val drag = remember { DragSel() }
    val edge = with(LocalDensity.current) { 90.dp.toPx() }
    BackHandler(onBack = onDone)

    fun paint(pos: Offset) {
        val c = keyAt(grid, pos) ?: return
        if (c == drag.last) return
        drag.last = c
        val i0 = n.cs.indexOf(drag.anchor); val i1 = n.cs.indexOf(c)
        if (i0 < 0 || i1 < 0) return
        val lo = minOf(i0, i1); val hi = maxOf(i0, i1)
        var ch = false
        n.cs.forEachIndexed { i, x ->
            val want = if (i in lo..hi) drag.on else x in drag.orig
            if ((x in sel) != want) { ch = true; if (want) sel.add(x) else sel.remove(x) }
        }
        if (ch) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    // 끄는 동안 위·아래 끝에 손가락이 있으면 저절로 넘기기
    LaunchedEffect(dragging) {
        while (dragging) {
            withFrameNanos { }
            val y = lastPos.y
            val v = when { y < edge -> -(edge - y) / 6f; y > gridH - edge -> (y - gridH + edge) / 6f; else -> 0f }
            if (v != 0f) { grid.scrollBy(v); paint(lastPos) }
        }
    }

    Page {
        PageTop(if (sel.isEmpty()) "뺄 한자 고르기" else "${sel.size}자 선택됨", onDone, sub = if (sel.isEmpty()) "${n.cs.size}자" else null) {
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(Hz.Seal).clickable(onClick = onDone).padding(horizontal = 18.dp, vertical = 8.dp),
            ) { Text("저장", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Color.White) }
        }
        Box(Modifier.weight(1f)) {
            if (n.cs.isEmpty()) Empty("단어장에 남은 한자가 없어요.")
            val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = grid,
                userScrollEnabled = !dragging,
                contentPadding = PaddingValues(bottom = bottom + 100.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp)
                    .onSizeChanged { gridH = it.height }
                    .pointerInput(n.cs) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val start = keyAt(grid, down.position) ?: return@awaitEachGesture
                            // 꾹 누르기를 기다림: 그 전에 떼면 탭, 움직이면 그냥 스크롤
                            var result = 0   // 0 꾹 누름 · 1 탭 · 2 움직임/취소
                            withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                while (true) {
                                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                                    val ch = ev.changes.firstOrNull { it.id == down.id }
                                    if (ch == null || !ch.pressed) { result = if (ch == null) 2 else 1; break }
                                    if ((ch.position - down.position).getDistance() > viewConfiguration.touchSlop) { result = 2; break }
                                }
                            }
                            if (result == 1) {
                                if (start in sel) sel.remove(start) else sel.add(start)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                return@awaitEachGesture
                            }
                            if (result == 2) return@awaitEachGesture
                            // 끌어서 고르기
                            drag.anchor = start; drag.on = start !in sel; drag.orig = sel.toSet(); drag.last = null
                            dragging = true; lastPos = down.position
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            paint(down.position)
                            while (true) {
                                val ev = awaitPointerEvent(PointerEventPass.Initial)
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                ch.consume()
                                if (!ch.pressed) break
                                lastPos = ch.position
                                paint(ch.position)
                            }
                            dragging = false
                        }
                    },
            ) {
                items(n.cs, key = { it }) { c ->
                    val x = d[c] ?: return@items
                    NoteCard(x, null, check = c in sel)
                }
            }
            // 고르면 아래에서 올라오는 '단어장에서 빼기'
            androidx.compose.animation.AnimatedVisibility(
                sel.isNotEmpty(),
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 18.dp),
                enter = slideInVertically { it * 2 }, exit = slideOutVertically { it * 2 },
            ) {
                Column(
                    Modifier.shadow(10.dp, RoundedCornerShape(30.dp)).clip(RoundedCornerShape(30.dp)).background(Nc.Dark)
                        .clickable {
                            val k = sel.size
                            vm.store.save(n.copy(cs = n.cs.filter { it !in sel }))
                            sel.clear()
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            toast("${k}자를 뺐어요")
                        }
                        .padding(horizontal = 34.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("🗑", fontSize = 20.sp)
                    Text("단어장에서 빼기", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

/** 끌어서 고르기 상태 (다시 그리기와 상관없는 값) */
private class DragSel {
    var anchor: String = ""
    var on: Boolean = true
    var orig: Set<String> = emptySet()
    var last: String? = null
}

/** 손가락 자리에 있는 카드 (격자 안 좌표, 위 여백 0 이라 화면 좌표 그대로) */
private fun keyAt(grid: LazyGridState, p: Offset): String? =
    grid.layoutInfo.visibleItemsInfo.firstOrNull {
        val x = it.offset.x; val y = it.offset.y - grid.layoutInfo.viewportStartOffset
        p.x >= x && p.x < x + it.size.width && p.y >= y && p.y < y + it.size.height
    }?.key as? String

/** ✍️ 손글씨: ML Kit 인식 모델 받기·지우기 · 손글씨 기록 내보내기 (웹 설정의 같은 항목) */
@Composable
private fun InkSettings(vm: NotesViewModel) {
    val st by vm.recognizer.state.collectAsStateWithLifecycle()
    val cnt by vm.inkLog.count.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val toast = rememberToast()
    var armed by remember { mutableStateOf(false) }
    SetLabel("✍️ 손글씨")

    when (st) {
        Recognizer.State.READY -> SetRow(
            "🧠", "손글씨 인식 모델 · 받았어요", if (armed) "한 번 더 누르면 지워요 · 지우면 옛 방식으로 채점해요" else "누르면 모델을 지울 수 있어요 (약 20MB)", warn = armed,
            onClick = { if (!armed) armed = true else { armed = false; scope.launch { vm.recognizer.delete(); toast("모델을 지웠어요") } } },
        )
        Recognizer.State.DL -> SetRow("📥", "손글씨 인식 모델 · 받는 중…", "잠시만 기다려 주세요", onClick = {})
        Recognizer.State.CHECK -> SetRow("🧠", "손글씨 인식 모델", "확인하는 중…", onClick = {})
        else -> SetRow(
            "🧠", "손글씨 인식 모델 받기", if (st == Recognizer.State.FAIL) "이 폰에서는 쓸 수 없어요 · 옛 방식으로 채점해요" else "약 20MB · 한 번만 · 와이파이에서 받는 걸 추천해요",
            onClick = {
                toast("📥 손글씨 인식 모델을 받고 있어요…")
                scope.launch { toast(if (vm.recognizer.download()) "✓ 다 받았어요 · 이제 쓴 글자를 더 정확하게 알아봐요" else "모델을 받지 못했어요 · 인터넷 연결을 확인하고 다시 받아 주세요") }
            },
        )
    }
    SetRow(
        "📤", "손글씨 기록 내보내기", "써 보기에서 낸 글씨 ${cnt}개 · 채점 기준을 맞추는 데 써요",
        onClick = { if (!vm.inkLog.export()) toast("아직 기록이 없어요 · ✍️ 써 보기를 해 보세요") },
    )
}
