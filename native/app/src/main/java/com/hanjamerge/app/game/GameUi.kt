package com.hanjamerge.app.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hanjamerge.app.notes.hzText
import com.hanjamerge.app.ui.components.hzStyle
import com.hanjamerge.app.ui.theme.Hz
import kotlinx.coroutines.delay

/** 게임 안 알림 한 줄 (웹 #toast): 위쪽 가운데 먹색 알약, 2.3초. 한자는 한자 글꼴로 */
@Stable
class GameToast {
    var msg by mutableStateOf<String?>(null); private set
    var n by mutableIntStateOf(0); private set
    fun show(m: String) { msg = m; n++ }
    fun hide() { msg = null }
}

@Composable
fun BoxScope.ToastHost(t: GameToast, topPad: Int = 70) {
    LaunchedEffect(t.n) { if (t.msg != null) { delay(2300); t.hide() } }
    AnimatedVisibility(
        t.msg != null, enter = fadeIn() + slideInVertically { -it / 4 }, exit = fadeOut(),
        modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = topPad.dp, start = 18.dp, end = 18.dp),
    ) {
        Text(
            hzText(t.msg ?: ""), fontSize = 14.sp, color = Color.White, textAlign = TextAlign.Center, lineHeight = 21.sp,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xEB2B1D12)).padding(horizontal = 16.dp, vertical = 9.dp),
        )
    }
}

/** 게임 창 (웹 .dlg): 종이색 둥근 카드 + 제목 줄(✕) */
@Composable
fun GameDialog(title: String?, onDismiss: () -> Unit, badge: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(14.dp).widthIn(max = 400.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Hz.Paper)
                .verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
        ) {
            if (title != null) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title, fontSize = if (badge) 12.5.sp else 16.sp, fontWeight = FontWeight.ExtraBold, color = if (badge) Color.White else Hz.Ink,
                    modifier = if (badge) Modifier.clip(RoundedCornerShape(99.dp)).background(Hz.Seal).padding(horizontal = 10.dp, vertical = 3.dp) else Modifier,
                )
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
                    Text("✕", fontSize = 17.sp, color = Hz.Ink2)
                }
            }
            content()
        }
    }
}

/** 힌트 카드 한 장 (웹 .hc): 한자 + 작은 글씨. q = ？ 카드 */
@Composable
fun HintCard(g: String, small: String, q: Boolean = false, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.defaultMinSize(minWidth = 72.dp).clip(shape).background(if (q) Color(0xFFEFE5D0) else Hz.Card)
            .border(2.dp, if (q) Hz.Dash else Hz.Paper2, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(g, style = hzStyle(30), color = if (q) Hz.Ink2 else Hz.Ink)
        Text(small, fontSize = 11.sp, color = Hz.Ink2, maxLines = 1)
    }
}

@Composable
fun Eq(vararg cards: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        cards.forEachIndexed { i, c ->
            if (i > 0) Text(if (i == cards.size - 1) "=" else "+", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Hz.Ink2, modifier = Modifier.padding(horizontal = 6.dp))
            c()
        }
    }
}

/** 가운데 큰 안내 문장 (웹 .say) · 작은 안내 (.meta) */
@Composable
fun Say(t: String) = Text(hzText(t), fontSize = 15.sp, color = Hz.Ink, textAlign = TextAlign.Center, lineHeight = 24.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))

@Composable
fun Meta(t: String) = Text(t, fontSize = 12.5.sp, color = Hz.Ink2, textAlign = TextAlign.Center, lineHeight = 19.sp, modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp))

/** 위에서 내려오는 힌트 알림 (웹 #hintNote) */
@Composable
fun BoxScope.HintNoteHost(note: Rules.Note?, onClick: () -> Unit, onGone: () -> Unit) {
    LaunchedEffect(note) { if (note != null) { delay(4200); onGone() } }
    AnimatedVisibility(
        note != null, enter = slideInVertically { -it * 2 }, exit = slideOutVertically { -it * 2 },
        modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 12.dp, start = 12.dp, end = 12.dp),
    ) {
        val n = note ?: Rules.Note("", "", false)
        Row(
            Modifier.shadow(8.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)).background(Color(0xFFFFF6DC))
                .border(2.dp, Color(0xFFF0C75E), RoundedCornerShape(16.dp)).clickable(onClick = onClick)
                .padding(start = 12.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("💡", fontSize = 26.sp)
            Spacer(Modifier.size(10.dp))
            Column {
                Text(n.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Hz.Ink)
                Text(n.sub, fontSize = 12.sp, color = Hz.Ink2)
            }
            if (n.act) {
                Spacer(Modifier.size(8.dp))
                Text("힌트 보기", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Hz.Seal).padding(horizontal = 10.dp, vertical = 6.dp))
            }
        }
    }
}
