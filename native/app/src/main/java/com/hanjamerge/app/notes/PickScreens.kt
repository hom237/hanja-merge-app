package com.hanjamerge.app.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hanjamerge.app.book.BookSearch
import com.hanjamerge.app.data.HanjaData
import com.hanjamerge.app.ui.components.Btn
import com.hanjamerge.app.ui.components.Field
import com.hanjamerge.app.ui.components.IconBtn
import com.hanjamerge.app.ui.components.PageTop
import com.hanjamerge.app.ui.components.hzStyle
import com.hanjamerge.app.ui.components.rememberToast
import com.hanjamerge.app.ui.theme.Hz

/** 화면 바탕 (종이색 · 상태 표시줄 비키기) */
@Composable
fun Page(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().background(Hz.Paper).statusBarsPadding().imePadding(), content = content)

// ── 단어장 고르기 (웹 openList) ─────────────────────────────
@Composable
fun NotesListScreen(onBack: () -> Unit, onOpen: (String) -> Unit, onNew: () -> Unit, vm: NotesViewModel = viewModel()) {
    val notes by vm.notes.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    vm.srs.collectAsStateWithLifecycle().value   // 학습 기록이 바뀌면 '복습 k' 다시 셈
    Page {
        PageTop("나만의 단어장", onBack) { IconBtn("＋", onNew, size = 30) }
        val L = notes ?: return@Page
        if (L.isEmpty()) {
            Empty("주제를 정해서 단어장을 만들어 보세요.\n오른쪽 위 ＋를 누르면 가진 한자 중에서 골라 담을 수 있어요.", Modifier.padding(horizontal = 16.dp))
            return@Page
        }
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        LazyColumn(
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = bottom + 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(L, key = { it.id }) { n ->
                val due = vm.dueCount(n, now)
                Row(
                    Modifier.fillMaxWidth().paperCard(16).clickable { onOpen(n.id) }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NoteThumb(n.cs, 50, 48)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(n.name, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Hz.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row {
                            Text("${n.cs.size}자", fontSize = 12.sp, color = Hz.Ink2)
                            if (due > 0) Text(" · 복습 $due", fontSize = 12.sp, color = Hz.Seal, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text("›", fontSize = 22.sp, color = Hz.Ink2)
                }
            }
        }
    }
}

/** 가진 한자 순서: 단계 → 부수 카드 먼저 → 도감 순서 (웹 selPane). 합성 보드에서 모은 글자만 */
fun ownedSorted(d: HanjaData, owned: Collection<String>): List<String> =
    owned.toHashSet().let { o -> d.chars.filter { it.c in o } }.sortedWith(compareBy({ it.stage }, { if (it.base) 0 else 1 }, { d.order[it.c] ?: 0 })).map { it.c }

/** 한자 고르기 칸: 검색 + 5칸 격자 (웹 selPane). sel 은 바깥에서 들고 있음 */
@Composable
private fun SelPane(d: HanjaData, all: List<String>, sel: MutableList<String>, modifier: Modifier = Modifier) {
    var q by rememberSaveable { mutableStateOf("") }
    val searcher = remember(d) { BookSearch(d) }
    val shown = remember(q, all) {
        val r = searcher.search(q) ?: return@remember all
        val set = all.toHashSet()
        (r.main + r.sub).filter { it in set }
    }
    Column(modifier) {
        Field(q, { q = it }, "한자 · 뜻 · 음 · ひらがな로 찾기", leading = "🔍", modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        if (shown.isEmpty()) Empty("맞는 한자가 없어요")
        LazyVerticalGrid(
            columns = GridCells.Fixed(5),
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 8.dp, start = 2.dp, end = 2.dp),
        ) {
            items(shown, key = { it }) { c ->
                val on = c in sel
                Box {
                    Column(
                        Modifier.fillMaxWidth()
                            .paperCard(12, if (on) Color(0xFFDFE9F3) else Hz.Card)
                            .clickable { if (on) sel.remove(c) else sel.add(c) }
                            .padding(top = 6.dp, bottom = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(c, style = hzStyle(26).copy(lineHeight = 30.sp), color = Hz.Ink)
                        Text(d[c]?.ko.orEmpty(), fontSize = 9.5.sp, color = Hz.Ink2, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 1.dp))
                    }
                    if (on) Box(
                        Modifier.align(Alignment.TopEnd).size(19.dp).clip(CircleShape).background(Hz.Bp),
                        contentAlignment = Alignment.Center,
                    ) { Text("✓", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.ExtraBold) }
                }
            }
        }
    }
}

// ── 새 단어장: 이름 + 가진 한자에서 여러 개 골라 담기 (웹 newNote) ─────────
@Composable
fun NewNoteScreen(pre: String?, onBack: () -> Unit, onMade: (Note) -> Unit, vm: NotesViewModel = viewModel()) {
    val data by vm.data.collectAsStateWithLifecycle()
    val toast = rememberToast()
    val d = data ?: return
    val gs by vm.game.s.collectAsStateWithLifecycle()
    val all = remember(d, gs?.owned) { ownedSorted(d, gs?.owned ?: emptyList()) }
    val sel = remember { mutableStateListOf<String>().apply { if (pre != null) add(pre) } }
    var name by rememberSaveable { mutableStateOf("") }
    var need by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (pre == null) fr.requestFocus() }
    Page {
        PageTop("새 단어장", onBack)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Field(name, { name = it.take(20); need = false }, "주제 (예: 자연, 몸, JLPT N4)", big = true, error = need, modifier = Modifier.fillMaxWidth().focusRequester(fr))
            Text("담을 한자를 눌러 고르세요 (가진 한자 ${all.size}자)", fontSize = 13.sp, color = Hz.Ink2, modifier = Modifier.padding(top = 10.dp, bottom = 8.dp))
            SelPane(d, all, sel, Modifier.weight(1f))
        }
        SelBar(
            put = if (sel.isEmpty()) "만들기" else "만들고 ${sel.size}자 담기",
            onClear = { sel.clear() },
            onPut = {
                val v = name.trim()
                if (v.isEmpty()) { need = true; fr.requestFocus(); toast("단어장 이름을 적어 주세요"); return@SelBar }
                val order = all.filter { it in sel }
                val n = vm.store.create(v, order)
                toast("📒 ${n.name} 만들었어요" + if (order.isNotEmpty()) " · ${order.size}자" else "")
                onMade(n)
            },
        )
    }
}

// ── 있는 단어장에 더 담기/빼기 (웹 pickChars) ───────────────
@Composable
fun PickCharsScreen(id: String, onDone: () -> Unit, vm: NotesViewModel = viewModel()) {
    val data by vm.data.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val toast = rememberToast()
    val d = data ?: return
    val n = notes?.firstOrNull { it.id == id } ?: return
    val gs by vm.game.s.collectAsStateWithLifecycle()
    val all = remember(d, gs?.owned) { ownedSorted(d, gs?.owned ?: emptyList()) }
    val sel = remember(id) { mutableStateListOf<String>().apply { addAll(n.cs) } }
    val done = {
        val cs = n.cs.filter { it in sel } + all.filter { it in sel && it !in n.cs }
        vm.store.save(n.copy(cs = cs))
        if (sel.isNotEmpty()) toast("📒 ${n.name}에 ${sel.size}자")
        onDone()
    }
    androidx.activity.compose.BackHandler(onBack = done)
    Page {
        PageTop(n.name, done)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text("담을 한자를 눌러 고르세요 (가진 한자 ${all.size}자)", fontSize = 13.sp, color = Hz.Ink2, modifier = Modifier.padding(bottom = 8.dp))
            SelPane(d, all, sel, Modifier.weight(1f))
        }
        SelBar(put = if (sel.isEmpty()) "담지 않고 나가기" else "${sel.size}자 담기", onClear = { sel.clear() }, onPut = done)
    }
}

@Composable
private fun SelBar(put: String, onClear: () -> Unit, onPut: () -> Unit) {
    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Btn("모두 풀기", onClear, primary = false)
        Btn(put, onPut, Modifier.weight(1f))
    }
}
