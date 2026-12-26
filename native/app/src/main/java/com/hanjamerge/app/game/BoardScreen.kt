package com.hanjamerge.app.game

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hanjamerge.app.HanjaApp
import com.hanjamerge.app.ui.components.hzStyle
import com.hanjamerge.app.ui.theme.Hz
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val GooFill = Color(0xFFFFEFBF)
private val GooLip = Color(0xFFE5BD62)
private val GooShadow = Color(0x61D7911E)
private val Gold = Color(0xFFF0B83C)

/**
 * 🎴 합성 보드 (웹 메인 화면): 카드를 끌어 겹치면 합성 · 붙이는 방향이 중요 · 꾹 누르면 복사 · 휴지통 · 빈 곳 꾹 = 정렬/비우기.
 * 아래: 📒 단어장 · ＋ 한자 쓰기 · 💡 힌트. 위: 정리 · 도감(모은 수) · 다음 해방까지
 */
@Composable
fun BoardScreen(onBook: () -> Unit, onNotes: () -> Unit, onWrite: () -> Unit, onDetail: (String, String) -> Unit) {
    val app = LocalContext.current.applicationContext as HanjaApp
    val store = app.game
    val rules by store.rules.collectAsStateWithLifecycle()
    val save by store.s.collectAsStateWithLifecycle()
    val r = rules; val s0 = save
    if (r == null || s0 == null) {
        Box(Modifier.fillMaxSize().background(Hz.Paper), contentAlignment = Alignment.Center) { Text("보드를 펼치는 중…", color = Hz.Ink2) }
        return
    }
    val scope = rememberCoroutineScope()
    val toast = remember { GameToast() }
    val board = remember(r) { Board(store, r, app.haptic, scope, toast::show, onDetail).also { it.load(s0) } }
    var hintOpen by remember { mutableStateOf(false) }
    var unlock by remember { mutableStateOf<List<Int>>(emptyList()) }
    val note by store.pendingNote.collectAsStateWithLifecycle()

    val sTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding().value
    val nBot = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().value

    BoxWithConstraints(Modifier.fillMaxSize().background(Hz.Paper)) {
        board.bw = maxWidth.value; board.bh = maxHeight.value
        board.top = sTop + 52f + 6f; board.bottomPad = 110f + nBot
        val pillBottom = sTop + 68f + 28f
        val trash = floatArrayOf(16f, board.bh - nBot - 26f - 58f, 74f, board.bh - nBot - 26f)

        LaunchedEffect(board) {
            board.seed(s0)
            launch { store.pendingAdd.collect { if (it.isNotEmpty()) { store.pendingAdd.value = emptyList(); board.addFromOutside(it) } } }
            launch { store.pendingSpawn.collect { if (it) { store.pendingSpawn.value = false; store.s.value?.hint?.let { h -> board.spawnHint(h.c) } } } }
            launch { store.pendingToast.collect { m -> if (m != null) { store.pendingToast.value = null; toast.show(m) } } }
            val u = store.pendingUnlock.value
            if (u.isNotEmpty()) { store.pendingUnlock.value = emptyList(); delay(250); unlock = u; app.haptic.heavy() }
        }

        // 모눈 종이 바탕
        Canvas(Modifier.fillMaxSize()) {
            val g = 32.dp.toPx(); val c = Color(0x17967850)
            var x = 0f; while (x < size.width) { drawLine(c, Offset(x, 0f), Offset(x, size.height), 1f); x += g }
            var y = 0f; while (y < size.height) { drawLine(c, Offset(0f, y), Offset(size.width, y), 1f); y += g }
        }
        // 가운데 큰 안내 (흐리게)
        val empty = board.tiles.isEmpty()
        Column(Modifier.align(Alignment.Center).padding(horizontal = 24.dp).alpha(if (empty) .24f else .14f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (empty) "＋ 눌러 한자 쓰기" else "끌어서 겹치면 합성", style = hzStyle(36), color = Hz.Ink, textAlign = TextAlign.Center)
            Text(if (empty) "아래 버튼으로 한자를 써서 꺼내 보세요" else "붙이는 방향이 중요해요 · 길게 누르면 복사", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Hz.Ink, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
        }

        // 카드들 + 손가락
        Box(
            Modifier.fillMaxSize().pointerInput(board) {
                val dn = density
                fun trashHit(fx: Float, fy: Float): Boolean {
                    if (fx >= trash[0] - 6 && fx <= trash[2] + 6 && fy >= trash[1] - 6 && fy <= trash[3] + 6) return true
                    val t = board.dragId?.let { board.tileOf(it) } ?: return false
                    val ix = min(t.x + board.TW, trash[2]) - max(t.x, trash[0]); val iy = min(t.y + board.TH, trash[3]) - max(t.y, trash[1])
                    return ix > 58 * .45f && iy > 58 * .45f
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val px = down.position.x / dn; val py = down.position.y / dn
                    val t = board.hit(px, py)
                    if (t == null) {   // 빈 곳: 꾹 누르면 메뉴
                        val r0 = withTimeoutOrNull(520L) { waitMoveOrUp(down.id, down.position, 10 * dn) { } }
                        if (r0 == null) { app.haptic.medium(); board.menuAt = Offset(px, py) }
                        return@awaitEachGesture
                    }
                    down.consume()
                    board.start(t, px, py)
                    var fx = px; var fy = py
                    val first = withTimeoutOrNull(520L) { waitMoveOrUp(down.id, down.position, 7 * dn) { fx = it.x / dn; fy = it.y / dn } }
                    when (first) {
                        "up" -> { board.end(); return@awaitEachGesture }
                        null -> board.duplicate(fx, fy)   // 꾹 눌러 복사
                        else -> { board.move(fx, fy); board.overTrash = trashHit(fx, fy) }
                    }
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        ch.consume()
                        fx = ch.position.x / dn; fy = ch.position.y / dn
                        board.move(fx, fy); board.overTrash = trashHit(fx, fy)
                    }
                    board.end()
                }
            },
        ) {
            GooLayer(board)
            board.tiles.forEach { t -> key(t.id) { TileView(board, t, r) } }
            BurstLayer(board)
        }

        // 위 줄
        Box(Modifier.fillMaxWidth().height((sTop + 60).dp).background(Brush.verticalGradient(0f to Hz.Paper, .7f to Hz.Paper, 1f to Hz.Paper.copy(alpha = 0f))))
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = (sTop + 10).dp), verticalAlignment = Alignment.CenterVertically) {
            Text(buildHead(), style = hzStyle(18), color = Hz.Ink)
            Spacer(Modifier.weight(1f))
            Pill("정리", Color(0xFFE9DCC2), Hz.Ink2) { board.askClear = true }
            Spacer(Modifier.width(8.dp))
            val total = r.d.chars.size; val have = s0.owned.size
            Box(Modifier.height(36.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFE9DCC2)).clickable(onClick = onBook)) {
                Row(Modifier.align(Alignment.Center).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("📖 도감", fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = Hz.Ink)
                    Text(" $have/$total", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Hz.Ink2)
                }
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0x1F503719)))
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(max(.02f, have / total.toFloat())).height(3.dp).background(Hz.Ink2))
            }
        }
        // 다음 해방까지 (카드가 밑에 있으면 흐리게)
        val nx = r.d.stages.getOrNull(s0.stage + 1)
        val pillOver = board.tiles.any { it.y < pillBottom && it.x + board.TW > board.bw - 190 }
        Text(
            if (nx == null) "🎉 모든 부수 해방!" else "🔒 ${s0.stage + 1}단계 해방까지 ${nx.need - r.compCount(s0.owned)}자",
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF8A5A00),
            modifier = Modifier.align(Alignment.TopEnd).padding(top = (sTop + 68).dp, end = 12.dp).alpha(if (pillOver) .25f else 1f)
                .clip(RoundedCornerShape(99.dp)).background(Color(0xFFFFF3D6)).clickable(enabled = !pillOver, onClick = onBook).padding(horizontal = 11.dp, vertical = 5.dp),
        )

        // 아래: 📒 / 🗑 · ＋ · 💡
        val dragging = board.dragging
        val trashA by animateFloatAsState(if (dragging) 1f else 0f, tween(150), label = "trash")
        val trashS by animateFloatAsState(if (board.overTrash) 1.15f else if (dragging) 1f else .6f, label = "trashS")
        Box(
            Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = (nBot + 26).dp).size(58.dp)
                .graphicsLayer { alpha = trashA; scaleX = trashS; scaleY = trashS }
                .clip(CircleShape).background(if (board.overTrash) Hz.Seal else Color(0xFFE9DCC2)),
            contentAlignment = Alignment.Center,
        ) { Text("🗑️", fontSize = 26.sp) }
        RoundBtn("📒", Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = (nBot + 30).dp).alpha(1f - trashA), enabled = !dragging, onClick = onNotes)
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = (nBot + 22).dp).size(68.dp)
                .shadow(8.dp, CircleShape, ambientColor = Hz.Seal, spotColor = Hz.Seal).clip(CircleShape).background(Hz.Seal).clickable(onClick = onWrite),
            contentAlignment = Alignment.Center,
        ) { Text("＋", fontSize = 38.sp, color = Color.White) }
        Box(Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = (nBot + 30).dp)) {
            if (s0.hint != null) {
                val inf = rememberInfiniteTransition(label = "hintRing")
                val k by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1800)), label = "k")
                Box(Modifier.size(60.dp).align(Alignment.Center).graphicsLayer { scaleX = 1 + k * .12f; scaleY = 1 + k * .12f; alpha = 1 - k }.border(2.dp, Color(0xFFF0C75E), CircleShape))
            }
            RoundBtn("💡", Modifier.align(Alignment.Center)) { hintOpen = true }
            Text(
                "${s0.hintN}", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp).clip(RoundedCornerShape(10.dp))
                    .background(if (s0.hintN == 0 && s0.hint == null) Color(0xFFB9AB92) else Hz.Seal).padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }

        // 빈 곳 꾹 메뉴
        board.menuAt?.let { at ->
            val w = 200f; val h = 130f
            val lx = if (at.x + w > board.bw - 10) max(10f, at.x - w) else at.x
            val ly = if (at.y + h > board.bh - 10) max(10f, at.y - h) else at.y
            val dn = androidx.compose.ui.platform.LocalDensity.current.density
            Popup(offset = IntOffset((lx * dn).roundToInt(), (ly * dn).roundToInt()), onDismissRequest = { board.menuAt = null }) {
                Box(Modifier.shadow(10.dp, RoundedCornerShape(16.dp))) {
                    BoardMenu(
                        onSort = { board.menuAt = null; board.sort(pillBottom) },
                        onClear = { board.menuAt = null; if (board.tiles.isEmpty()) toast.show("보드가 이미 비어 있어요") else board.askClear = true },
                    )
                }
            }
        }

        ToastHost(toast)
        val anyDlg = hintOpen || unlock.isNotEmpty() || board.pick != null || board.askClear
        HintNoteHost(if (anyDlg) null else note, onClick = { store.pendingNote.value = null; if (note?.act == true) hintOpen = true }, onGone = { store.pendingNote.value = null })
    }

    // 창들
    board.pick?.let { (a, b, opts) ->
        val ta = board.tileOf(a); val tb = board.tileOf(b)
        if (ta == null || tb == null) { board.pick = null }
        else PickDialog(r, ta.c, tb.c, opts, s0.owned.toSet(), onPick = { c -> board.pick = null; board.doMerge(a, b, c) }, onDismiss = { board.pick = null })
    }
    if (board.askClear) {
        if (board.tiles.isEmpty()) { board.askClear = false; toast.show("보드가 이미 비어 있어요") }
        else ClearDialog(onYes = { board.askClear = false; board.clear() }, onDismiss = { board.askClear = false })
    }
    if (hintOpen) HintDialog(store, r, toast::show, onSpawn = { board.spawnHint(it) }, onDismiss = { hintOpen = false })
    if (unlock.isNotEmpty()) UnlockDialog(r, unlock, onBook = { unlock = emptyList(); onBook() }, onDismiss = { unlock = emptyList() })
}

private fun buildHead() = androidx.compose.ui.text.buildAnnotatedString {
    append("한자 ")
    pushStyle(androidx.compose.ui.text.SpanStyle(color = Hz.Seal)); append("합성"); pop()
}

/** 다음 이벤트까지: 손을 떼면 "up", slop 넘게 움직이면 "move" */
private suspend fun AwaitPointerEventScope.waitMoveOrUp(id: PointerId, start: Offset, slop: Float, onPos: (Offset) -> Unit): String {
    var res: String? = null
    while (res == null) {
        val ev = awaitPointerEvent()
        val ch = ev.changes.firstOrNull { it.id == id }
        if (ch == null) { res = "up"; break }
        onPos(ch.position)
        if (!ch.pressed) res = "up"
        else if ((ch.position - start).getDistance() >= slop) { ch.consume(); res = "move" }
    }
    return res ?: "up"
}

@Composable
private fun Pill(t: String, bg: Color, fg: Color, onClick: () -> Unit) =
    Text(t, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = fg,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(bg).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp))

@Composable
private fun RoundBtn(t: String, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Box(
        modifier.size(52.dp).shadow(4.dp, CircleShape).clip(CircleShape).background(Color(0xFFFFF6DC)).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(t, fontSize = 24.sp) }

/** 카드 한 장 (웹 .tile): 66×72, 기본 카드는 흰 종이, 합성 한자는 살구색 */
@Composable
private fun TileView(b: Board, t: Tile, r: Rules) {
    val x = r.d[t.c]
    val drag = b.dragId == t.id
    val tgt = b.gT == t.id
    val gooed = b.gD != null && b.gD != "C" && (drag || tgt)
    val glued = b.gD == "C" && (drag || tgt)
    val (ax, ay) = if (gooed) b.squish else (1f to 1f)
    val nud = b.nudge[t.id] ?: Offset.Zero
    val px = when { drag -> b.cx; tgt && gooed -> t.x + b.tox; b.wobId == t.id -> t.x + b.wobX; else -> t.x + nud.x }
    val py = when { drag -> b.cy; tgt && gooed -> t.y + b.toy; b.wobId == t.id -> t.y + b.wobY; else -> t.y + nud.y }
    // 톡 나타나기
    val pop = remember(t.id) { Animatable(if (b.born.containsKey(t.id)) .3f else 1f) }
    LaunchedEffect(t.id) { if (pop.value < 1f) { pop.animateTo(1f, spring(dampingRatio = .45f, stiffness = 500f)); b.born.remove(t.id) } }
    val inf = rememberInfiniteTransition(label = "tile")
    val pulse by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "p")
    val mate = b.mates[t.id]
    val into by animateFloatAsState(if (drag && glued) .78f else 1f, tween(150), label = "into")
    val sc = pop.value * into * (if (tgt && glued) 1f + pulse * .06f else 1f)
    val comp = x?.base == false
    val bg = when { gooed -> Color.Transparent; glued -> GooFill; comp -> Color(0xFFFFF6E6); else -> Color(0xFFFFFDF6) }
    val lip = when { gooed -> Color.Transparent; glued -> Color(0xFFE8C36A); comp -> Color(0xFFE9C98F); else -> Color(0xFFE2D2B2) }
    Box(
        Modifier.offset { IntOffset((px * density).roundToInt(), (py * density).roundToInt()) }
            .size(66.dp, 72.dp)
            .graphicsLayer {
                scaleX = sc * ax; scaleY = sc * ay
                alpha = (if (drag && glued) .7f else 1f) * (if (drag && b.overTrash) .6f else 1f) * min(1f, pop.value + .2f)
            },
    ) {
        Box(
            Modifier.fillMaxSize()
                .then(if (drag && !gooed) Modifier.shadow(12.dp, RoundedCornerShape(14.dp)) else Modifier)
                .drawBehind {
                    val cr = CornerRadius(14.dp.toPx())
                    if (mate != null) {   // 짝 카드 반짝이기
                        val w = (2f + pulse * .5f).dp.toPx(); val glow = (4f + pulse * 10f).dp.toPx()
                        drawRoundRect(Color(0xFFFFC846).copy(alpha = .25f + pulse * .3f), Offset(-glow / 2, -glow / 2), Size(size.width + glow, size.height + glow), CornerRadius(cr.x + glow / 2))
                        drawRoundRect(Gold, Offset(-w, -w), Size(size.width + 2 * w, size.height + 2 * w), CornerRadius(cr.x + w))
                    }
                    drawRoundRect(lip, Offset(0f, 2.dp.toPx()), size, cr)
                    drawRoundRect(bg, Offset.Zero, size, cr)
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(t.c, style = hzStyle(40).copy(lineHeight = 42.sp), color = Hz.Ink, modifier = Modifier.graphicsLayer { val k = if (drag) 1.08f else 1f; scaleX = k; scaleY = k })
                Text(x?.ko ?: "", fontSize = 10.sp, color = Hz.Ink2, maxLines = 1)
            }
        }
        if (mate == true) Text("✨", fontSize = 17.sp, modifier = Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-10).dp).graphicsLayer { val k = .8f + pulse * .3f; scaleX = k; scaleY = k; rotationZ = -10 + pulse * 20 })
    }
}

/** 붙은 두 카드 바탕: 둥근 사각형 둘 + 가운데 '목'(벌어질수록 가늘어짐) — 웹 #goo 를 직접 그림 */
@Composable
private fun GooLayer(b: Board) {
    val g = b.gT?.let { b.tileOf(it) } ?: return
    val d = b.gD ?: return
    if (d == "C" || b.dragId == null) return
    Canvas(Modifier.fillMaxSize()) {
        val k = density
        val TW = b.TW; val TH = b.TH
        val (ax, ay) = b.squish
        val tx = g.x + b.tox; val ty = g.y + b.toy; val cx = b.cx; val cy = b.cy
        val hz = d == "L" || d == "R"
        val bx: Float; val by: Float; val bw: Float; val bh: Float
        if (hz) {
            val lx = if (d == "L") cx + TW else tx + TW; val rx2 = if (d == "L") tx else cx
            val gap = rx2 - lx; val f = min(1f, max(0f, gap / 14)); val th = TH * (.72f - .54f * f)
            bx = lx - 14; bw = gap + 28; by = (cy + ty) / 2 + TH / 2 - th / 2; bh = th
        } else {
            val ty1 = if (d == "T") cy + TH else ty + TH; val by2 = if (d == "T") ty else cy
            val gap = by2 - ty1; val f = min(1f, max(0f, gap / 14)); val th = TW * (.72f - .54f * f)
            by = ty1 - 14; bh = gap + 28; bx = (cx + tx) / 2 + TW / 2 - th / 2; bw = th
        }
        fun blob(dy: Float, col: Color, grow: Float) {
            fun card(x: Float, y: Float) {
                withTransform({ scale(ax, ay, Offset((x + TW / 2) * k, (y + TH / 2 + dy) * k)) }) {
                    drawRoundRect(col, Offset((x + 1.5f - grow) * k, (y + 1.5f + dy - grow) * k), Size((TW - 3 + 2 * grow) * k, (TH - 3 + 2 * grow) * k), CornerRadius((13 + grow) * k))
                }
            }
            card(tx, ty); card(cx, cy)
            if (bw > 0 && bh > 0) drawRoundRect(col, Offset((bx - grow) * k, (by + dy - grow) * k), Size((bw + 2 * grow) * k, (bh + 2 * grow) * k), CornerRadius((min(bw, bh) / 2 + grow) * k))
        }
        blob(6f, GooShadow, 3f)
        blob(2f, GooLip, 0f)
        blob(0f, GooFill, 0f)
    }
}

/** 합성 반짝이: 12개가 둥글게 퍼지며 사라짐 */
@Composable
private fun BurstLayer(b: Board) {
    if (b.bursts.isEmpty()) return
    var now by remember { mutableLongStateOf(System.nanoTime()) }
    LaunchedEffect(b.bursts.size) { while (b.bursts.isNotEmpty()) withFrameNanos { now = System.nanoTime() } }
    Canvas(Modifier.fillMaxSize()) { drawBursts(b, now) }
}

private fun DrawScope.drawBursts(b: Board, now: Long) {
    val k = density
    b.bursts.forEach { bu ->
        val p = ((now - bu.id) / 600_000_000f).coerceIn(0f, 1f)
        if (p >= 1f) return@forEach
        val e = 1 - (1 - p) * (1 - p)
        for (i in 0 until 12) {
            val a = i / 12f * 2 * PI.toFloat(); val dist = 50f + ((bu.id / 7 + i * 13) % 30)
            val x = bu.x + cos(a) * dist * e; val y = bu.y + sin(a) * dist * e
            drawCircle(if (i % 2 == 1) Hz.Gold else Hz.Seal, 5 * k * (1 - .8f * e), Offset(x * k, y * k), alpha = 1 - p)
        }
    }
}
