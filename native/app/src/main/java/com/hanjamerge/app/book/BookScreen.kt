package com.hanjamerge.app.book

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hanjamerge.app.data.HanjaData
import com.hanjamerge.app.ui.components.HanjaCard
import com.hanjamerge.app.ui.components.LockedCard
import com.hanjamerge.app.game.GameSave
import com.hanjamerge.app.game.Rules
import com.hanjamerge.app.ui.components.hzStyle
import com.hanjamerge.app.ui.theme.HanjaFont
import com.hanjamerge.app.ui.theme.Hz

/** 도감: 단계별 / 부수별 / 검색. 아직 못 모은 글자는 ？·🔒 카드(누르면 뜻·만드는 법) */
@Composable
fun BookScreen(onOpen: (String) -> Unit, onNotes: () -> Unit = {}, onBack: (() -> Unit)? = null, vm: BookViewModel = viewModel()) {
    val game = (androidx.compose.ui.platform.LocalContext.current.applicationContext as com.hanjamerge.app.HanjaApp).game
    val gs by game.s.collectAsStateWithLifecycle()
    val rules by game.rules.collectAsStateWithLifecycle()
    val kvAll by (androidx.compose.ui.platform.LocalContext.current.applicationContext as com.hanjamerge.app.HanjaApp).repo.kv.collectAsStateWithLifecycle()
    var locked by remember { mutableStateOf<String?>(null) }
    var hintOpen by remember { mutableStateOf(false) }
    val onLocked: (String) -> Unit = { locked = it }
    val data by vm.data.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val foldStg by vm.foldStg.collectAsStateWithLifecycle()
    val foldRad by vm.foldRad.collectAsStateWithLifecycle()
    val result by vm.result.collectAsStateWithLifecycle()

    Column(
        Modifier
            .fillMaxSize()
            .background(Hz.Paper)
            .statusBarsPadding()
            .imePadding()
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) Text("‹", fontSize = 30.sp, color = Hz.Ink, modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onBack).padding(end = 10.dp))
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontFamily = HanjaFont, fontWeight = FontWeight.Black)) { append("図") }
                        append(" 한자 도감")
                    },
                    fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Hz.Ink, modifier = Modifier.weight(1f),
                )
                // 📒 나만의 단어장
                Text(
                    "📒 단어장", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Hz.Ink,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Hz.SortBg).clickable(onClick = onNotes).padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
            Spacer(Modifier.size(10.dp))
            SearchBox(query, vm::setQuery)
            if (query.isBlank()) {
                Spacer(Modifier.size(8.dp))
                SortToggle(sort, vm::setSort)
            }
        }

        val d = data
        when {
            error != null -> Message("도감 데이터를 못 읽었어요.\n$error")
            d == null -> Message("도감을 펼치는 중…")
            else -> {
                val ctx = remember(gs, rules, onOpen) { BookCtx(gs?.owned?.toHashSet() ?: emptySet(), gs, rules, onOpen, onLocked) }
                val gridState = rememberLazyGridState()
                LaunchedEffect(query, sort) { gridState.scrollToItem(0) }
                val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = bottom + 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val r = result
                    if (r != null) searchItems(d, r.first, r.second, query, ctx)
                    else {
                        full {
                            Text(
                                "글자 위는 일본어 후리가나, 아래는 한국어 훈음이에요. 누르면 해설이 나와요.\n" +
                                    "모은 한자 ${ctx.owned.size}/${d.chars.size}자 · ？ 카드를 누르면 뜻과 만드는 법을 볼 수 있어요",
                                fontSize = 12.sp, color = Hz.Ink2, lineHeight = 18.sp,
                            )
                        }
                        if (sort == "rad") radItems(d, foldRad, vm::toggleRad, ctx)
                        else stageItems(d, foldStg, vm::toggleStage, ctx)
                        full {
                            Text(
                                "획 데이터: KanjiVG © Ulrich Apel, CC BY-SA 3.0 · 글꼴: Noto Serif JP (SIL OFL)",
                                fontSize = 11.sp, color = Hz.Ink2, modifier = Modifier.padding(top = 20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
    val r0 = rules
    if (r0 != null) {
        locked?.let { c -> com.hanjamerge.app.game.LockedDialog(c, game, r0, onHint = { locked = null; hintOpen = true }, onDismiss = { locked = null }, strokes = { kvAll?.get(it)?.s?.size ?: 0 }) }
        if (hintOpen) com.hanjamerge.app.game.HintDialog(game, r0, toast = { game.pendingToast.value = it },
            onSpawn = { game.pendingSpawn.value = true; onBack?.invoke() }, onDismiss = { hintOpen = false })
    }
}

private fun LazyGridScope.full(key: Any? = null, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

/** 도감 카드에 필요한 게임 진행 (모은 글자·단계) */
class BookCtx(val owned: Set<String>, val s: GameSave?, val r: Rules?, val onOpen: (String) -> Unit, val onLocked: (String) -> Unit)

private fun LazyGridScope.cards(d: HanjaData, keyPrefix: String, cs: List<String>, ctx: BookCtx) {
    val list = cs.mapNotNull { d[it] }
    items(list.size, key = { "$keyPrefix-$it" }) { i ->
        val x = list[i]; val s = ctx.s; val r = ctx.r
        if (s == null || r == null || x.c in ctx.owned) HanjaCard(x, onClick = { ctx.onOpen(x.c) })
        else {
            val open = r.cstage(x.c) <= s.stage
            LockedCard(
                x.c, x.base, if (x.base || !open) "🔒" else "${r.freePart(x.c)} + ?",
                can = !x.base && open && r.canMake(x.c, ctx.owned), onClick = { ctx.onLocked(x.c) },
            )
        }
    }
}

private fun LazyGridScope.stageItems(d: HanjaData, fold: Set<Int>, toggle: (Int) -> Unit, ctx: BookCtx) {
    d.stages.forEachIndexed { i, st ->
        full("sh$i") {
            SectionHeader(folded = i in fold, onClick = { toggle(i) }, right = "합성 ${st.comps.size}자", top = if (i == 0) 6.dp else 18.dp) {
                Text((if (i > 0) "${i}단계 · " else "") + st.n, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Hz.Ink)
            }
        }
        if (i !in fold) {
            full("sr$i") { SubLabel("부수") }
            cards(d, "s$i-r", st.r, ctx)
            if (st.comps.isNotEmpty()) {
                full("sc$i") { SubLabel("합성 한자") }
                cards(d, "s$i-c", st.comps, ctx)
            }
        }
    }
}

private fun LazyGridScope.radItems(d: HanjaData, fold: Set<String>, toggle: (String) -> Unit, ctx: BookCtx) {
    d.radGroups.forEachIndexed { gi, g ->
        full("rh$gi") {
            SectionHeader(folded = g.r in fold, onClick = { toggle(g.r) }, right = "${g.cs.size}자", top = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(g.r, style = hzStyle(22), color = Hz.Ink)
                    if (g.v != null) Text(" ${g.v}", style = hzStyle(16), color = Hz.Ink2)
                    Text("  ${g.name}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Hz.Ink)
                }
            }
        }
        if (g.r !in fold) cards(d, "r$gi", g.cs, ctx)
    }
}

private fun LazyGridScope.searchItems(d: HanjaData, r: BookSearch.Result, subTitle: String, raw: String, ctx: BookCtx) {
    if (r.size == 0) {
        full("none") {
            Text(
                "'${raw.trim()}'에 맞는 글자가 없어요.\n한자(木), 뜻(나무), 음(목), 초성(ㄴㅁ), 히라가나(き)로 찾아보세요.",
                fontSize = 13.5.sp, color = Hz.Ink2, lineHeight = 21.sp, modifier = Modifier.padding(vertical = 24.dp),
            )
        }
        return
    }
    full("rh") {
        Text(buildAnnotatedString { withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("${r.size}자") }; append(" 찾았어요") },
            fontSize = 13.sp, color = Hz.Ink, modifier = Modifier.padding(top = 4.dp, bottom = 2.dp))
    }
    cards(d, "m", r.main, ctx)
    if (r.sub.isNotEmpty()) {
        full("rs") { SubLabel(subTitle) }
        cards(d, "u", r.sub, ctx)
    }
}

@Composable
private fun SectionHeader(folded: Boolean, onClick: () -> Unit, right: String, top: androidx.compose.ui.unit.Dp, title: @Composable () -> Unit) {
    val rot by animateFloatAsState(if (folded) -90f else 0f, label = "car")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = top)
            .clickable(onClick = onClick)
            .drawBehind {
                val y = size.height - 1.dp.toPx()
                drawLine(Hz.Paper2, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx())
            }
            .padding(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("▼", fontSize = 11.sp, color = Hz.Ink2, modifier = Modifier.rotate(rot))
        Spacer(Modifier.width(7.dp))
        Box(Modifier.weight(1f)) { title() }
        Text(right, fontSize = 13.sp, color = Hz.Ink2)
    }
}

@Composable
private fun SubLabel(t: String) =
    Text(t, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Hz.Ink2, modifier = Modifier.padding(start = 2.dp, top = 4.dp))

@Composable
private fun Message(t: String) =
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(t, fontSize = 14.sp, color = Hz.Ink2, lineHeight = 22.sp)
    }

@Composable
private fun SearchBox(value: String, onChange: (String) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 15.sp, color = Hz.Ink),
        cursorBrush = SolidColor(Hz.Bp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Hz.Card)
                    .border(2.dp, if (focused) Hz.Bp else Hz.Paper2, RoundedCornerShape(14.dp))
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("🔍", fontSize = 15.sp, modifier = Modifier.padding(end = 8.dp))
                Box(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    if (value.isEmpty()) Text("한자 · 뜻 · 음 · ひらがな로 찾기", fontSize = 15.sp, color = Hz.Ink2.copy(alpha = .6f))
                    inner()
                }
                if (value.isNotEmpty()) {
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).clickable { onChange("") },
                        contentAlignment = Alignment.Center,
                    ) { Text("✕", fontSize = 14.sp, color = Hz.Ink2) }
                }
            }
        },
    )
}

@Composable
private fun SortToggle(sort: String, onSort: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(Hz.SortBg).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        listOf("stg" to "단계별", "rad" to "부수별").forEach { (k, label) ->
            val on = sort == k
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (on) Hz.Bp else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { onSort(k) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (on) androidx.compose.ui.graphics.Color.White else Hz.Ink2)
            }
        }
    }
}
