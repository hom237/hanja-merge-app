package com.hanjamerge.app.game

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hanjamerge.app.notes.hzText
import com.hanjamerge.app.ui.components.Btn
import com.hanjamerge.app.ui.components.hzStyle
import com.hanjamerge.app.ui.theme.Hz

/** 같은 재료로 만들 수 있는 글자가 둘 이상: 어느 글자를 만들지 고르게 해서 '붙는 자리'를 배우게 함 (웹 pickMerge) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PickDialog(r: Rules, a: String, b: String, opts: List<String>, owned: Set<String>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    GameDialog("어느 글자를 만들까요?", onDismiss) {
        Say("$a + ${b}로 만들 수 있는 글자가 ${opts.size}개예요.\n부품이 어디에 붙는지 잘 보고 골라 보세요.")
        FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            opts.forEach { c ->
                Box {
                    HintCard(c, r.ko(c), onClick = { onPick(c) })
                    if (c !in owned) Text("NEW", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color.White,
                        modifier = Modifier.align(Alignment.TopEnd).padding(2.dp).clip(RoundedCornerShape(6.dp)).background(Hz.Seal).padding(horizontal = 4.dp, vertical = 1.dp))
                }
            }
        }
    }
}

@Composable
fun ClearDialog(onYes: () -> Unit, onDismiss: () -> Unit) {
    GameDialog(null, onDismiss) {
        Text("보드를 비울까요?", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Hz.Ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        Meta("도감에 모은 한자는 그대로 남아요.")
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("취소", onDismiss, Modifier.weight(1f), primary = false)
            Btn("비우기", onYes, Modifier.weight(1f))
        }
    }
}

/** 단계 해방 (웹 showUnlock) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnlockDialog(r: Rules, stages: List<Int>, onBook: () -> Unit, onDismiss: () -> Unit) {
    val (rads, opened) = remember(stages) { r.unlockInfo(stages) }
    GameDialog(null, onDismiss) {
        Text("🔓", fontSize = 44.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(stages.joinToString(" · ") { "${it}단계" } + " 해방!", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(Hz.Seal).padding(horizontal = 10.dp, vertical = 3.dp))
        }
        Text(stages.joinToString(" · ") { r.d.stages[it].n }, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Hz.Ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
        Meta("새 부수 ${rads.size}개의 도면을 얻었어요")
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rads.forEach { c -> HintCard(c, r.ko(c)) }
        }
        Text(hzText("새 부수로 만들 수 있는 합성 한자가 ${opened}자 늘었어요!"), fontSize = 13.5.sp, color = Hz.Ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("도감에서 보기", onBook, Modifier.weight(1f), primary = false)
            Btn("좋아요", onDismiss, Modifier.weight(1f))
        }
    }
}

/**
 * 💡 힌트 (웹 openHint): 힌트 1개 = 글자 하나. ① 뜻 + 부품 하나 → ② 부품 둘(+붙이는 쪽) → 보드에 꺼내기.
 * 새 한자 3자마다 1개 충전, 최대 3개
 */
@Composable
fun HintDialog(store: GameStore, r: Rules, toast: (String) -> Unit, onSpawn: (String) -> Unit, onDismiss: () -> Unit) {
    val s0 = store.s.value ?: return
    var s by remember { mutableStateOf(s0) }
    fun set(f: (GameSave) -> GameSave) { store.update(f); s = store.s.value ?: s }
    val hint = s.hint?.takeIf { it.c !in s.owned && r.d[it.c] != null }
    androidx.compose.runtime.LaunchedEffect(Unit) { if (hint == null && s.hint != null) set { it.copy(hint = null) } }
    val owned = s.owned.toSet()
    GameDialog("💡 힌트", onDismiss) {
        if (hint == null) {
            val L = r.hintable(owned)
            when {
                L.isEmpty() -> {
                    Say("지금 가진 글자로 만들 수 있는 한자를\n모두 모았어요! 🎉")
                    Meta(if (s.stage + 1 < r.d.stages.size) "${s.stage + 1}단계를 해방하면 새 부수가 생겨요." else "모든 단계를 해방했어요.")
                }
                s.hintN <= 0 -> {
                    Say("힌트를 다 썼어요.")
                    Meta("새 한자를 ${Rules.HINT_EVERY - s.hintProg}자 더 만들면 1개 충전돼요.\n지금 가진 글자로 만들 수 있는 한자가 ${L.size}자 있어요.")
                }
                else -> {
                    Say("지금 가진 글자로 만들 수 있는 한자가\n${L.size}자 남아 있어요.")
                    Meta(r.hintMeta(s))
                    Btn("힌트 1개 쓰기", {
                        val c = r.hintPick(owned) ?: return@Btn
                        set { it.copy(hintN = it.hintN - 1, hint = Hint(c, 1)) }
                    }, Modifier.fillMaxWidth())
                }
            }
        } else {
            val x = r.d[hint.c]!!; val mp = r.freePart(hint.c); val p = x.p!!; val op = if (p[0] == mp) p[1] else p[0]
            val lv = hint.lv
            Eq({ HintCard(mp, r.ko(mp)) }, { if (lv >= 2) HintCard(op, r.ko(op)) else HintCard("？", "", q = true) }, { HintCard("？", "${x.hun} ？", q = true) })
            val req = r.reqOf(hint.c, op)
            Say(
                if (lv >= 2) "$mp${r.josa(mp, "과", "와")} $op${r.josa(op, "을", "를")} 겹쳐 보세요." +
                    (if (req.isNotEmpty()) "\n$op${r.josa(op, "을", "를")} ${mp}의 ${Rules.DIRKO[req[0].toString()]}에 붙여요." else "")
                else "뜻이 '${x.hun}'인 글자예요.\n$mp${r.josa(mp, "이", "가")} 들어가요. 나머지 하나는 뭘까요?",
            )
            Meta(r.hintMeta(s))
            if (lv < 2) Btn("하나 더 알려 주기", { set { it.copy(hint = hint.copy(lv = 2)) } }, Modifier.fillMaxWidth())
            else Btn("두 글자 보드에 꺼내기", { onSpawn(hint.c); onDismiss() }, Modifier.fillMaxWidth())
            if (s.hintN > 0) Text(
                "다른 글자로 바꾸기 (힌트 1개)", fontSize = 13.sp, color = Hz.Ink2, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(8.dp)).clickable {
                    var c = r.hintPick(owned); var k = 0
                    while (c == hint.c && k++ < 8) c = r.hintPick(owned)
                    if (c == null || c == hint.c) toast("바꿀 다른 글자가 없어요")
                    else set { it.copy(hintN = it.hintN - 1, hint = Hint(c, 1)) }
                }.padding(6.dp),
            )
        }
    }
}

/**
 * 🔍 아직 못 만든 한자 (웹 openLocked): 뜻·읽기 먼저 + 부품 하나 공짜. 만들 수 있으면 힌트로 나머지 부품
 * onHint = 힌트 창 열기
 */
@Composable
fun LockedDialog(c0: String, store: GameStore, r: Rules, onHint: () -> Unit, onDismiss: () -> Unit, strokes: (String) -> Int) {
    var c by remember { mutableStateOf(c0) }
    val s = store.s.value ?: return
    val x = r.d[c] ?: return
    val owned = s.owned.toSet()
    val open = r.cstage(c) <= s.stage
    GameDialog("🔍 아직 못 만든 한자", onDismiss) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFEFE5D0)), contentAlignment = Alignment.Center) {
                Text(if (x.base) c else "？", style = hzStyle(38), color = Hz.Ink2)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(x.ko, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Hz.Ink)
                val n = strokes(c)
                Text(hzText((if (n > 0) "${n}획 · " else "") + "音 ${x.on.ifEmpty { "—" }} · 訓 ${com.hanjamerge.app.detail.kunShow(x.kun).text}"), fontSize = 12.5.sp, color = Hz.Ink2)
            }
        }
        when {
            x.base || !open -> Say((if (x.base) "기본 카드예요.\n" else "") + r.lockInfo(c, s))
            r.canMake(c, owned) -> {
                val mp = r.freePart(c); val mine = s.hint?.c == c
                Eq({ HintCard(mp, r.ko(mp)) }, { HintCard("？", "", q = true) }, { HintCard("？", "${x.hun} ？", q = true) })
                Say("뜻이 '${x.hun}'인 글자예요.\n$mp${r.josa(mp, "이", "가")} 들어가요. 나머지 하나는 뭘까요?")
                Meta("✨ 지금 가진 카드로 만들 수 있어요" + if (mine) "" else " · ${r.hintMeta(s)}")
                when {
                    mine -> Btn("💡 힌트 이어서 보기", onHint, Modifier.fillMaxWidth())
                    s.hintN > 0 -> {
                        Btn("💡 나머지 부품 알려 주기 (힌트 1개)", {
                            store.update { it.copy(hintN = it.hintN - 1, hint = Hint(c, 2)) }; onHint()
                        }, Modifier.fillMaxWidth())
                        if (s.hint != null) Meta("지금 보던 힌트 글자는 이 글자로 바뀌어요")
                    }
                    else -> Btn("힌트를 다 썼어요", {}, Modifier.fillMaxWidth(), enabled = false)
                }
            }
            else -> {
                val p = x.p!!
                val pc: @Composable (String) -> Unit = { q ->
                    if (q in owned) HintCard(q, r.ko(q)) else HintCard("？", "${r.d[q]?.hun ?: ""} ？", q = true, onClick = { c = q })
                }
                Eq({ pc(p[0]) }, { pc(p[1]) }, { HintCard("？", "${x.hun} ？", q = true) })
                val miss = p.filter { it !in owned }.distinct()
                Say("먼저 " + miss.joinToString("와 ") { "뜻이 '${r.d[it]?.hun}'인 글자" } + "를 만들어야 해요.")
                Meta("？ 카드를 누르면 그 글자의 뜻을 볼 수 있어요")
            }
        }
    }
}

/** 빈 보드 꾹 누르기 메뉴 (웹 #bmenu) */
@Composable
fun BoardMenu(onSort: () -> Unit, onClear: () -> Unit) {
    Column(Modifier.width(200.dp).clip(RoundedCornerShape(16.dp)).background(Hz.Fig).padding(6.dp)) {
        MenuRow("▦", "정렬", "도감 순서대로 줄 맞추기", onSort)
        Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).height(1.dp).background(Color(0xFFEEE2C8)))
        MenuRow("🧹", "보드 비우기", "도감에 모은 한자는 그대로", onClear)
    }
}

@Composable
private fun MenuRow(ic: String, t: String, sub: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).clickable(onClick = onClick).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(ic, fontSize = 19.sp, textAlign = TextAlign.Center, modifier = Modifier.width(24.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(t, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Hz.Ink)
            Text(sub, fontSize = 11.5.sp, color = Hz.Ink2)
        }
    }
}
