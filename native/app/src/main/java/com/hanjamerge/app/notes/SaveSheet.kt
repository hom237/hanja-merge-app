package com.hanjamerge.app.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hanjamerge.app.ui.components.hzStyle
import com.hanjamerge.app.ui.components.rememberToast
import com.hanjamerge.app.ui.theme.Hz
import kotlinx.coroutines.launch

/** 상세 화면 위 📒 버튼: 담긴 단어장이 있으면 파랗게 + 개수 (웹 saveBtn) */
@Composable
fun SaveButton(c: String, onClick: () -> Unit, vm: NotesViewModel = viewModel()) {
    val notes by vm.notes.collectAsStateWithLifecycle()
    val k = notes?.count { c in it.cs } ?: 0
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).background(if (k > 0) Hz.Bp else Hz.SortBg).clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("📒", fontSize = 16.sp)
        Text(if (k > 0) " $k" else " 담기", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = if (k > 0) Color.White else Hz.Ink)
    }
}

/**
 * 저장 위치 시트 (웹 openSave): 줄을 누르면 담기/빼기, ＋는 시트를 내리고 새 단어장 화면으로.
 * 끌어올리면 화면 가득, 끌어내리거나 바깥을 누르면 닫힘 (ModalBottomSheet 기본 동작)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveSheet(c: String, ko: String, onDismiss: () -> Unit, onNew: () -> Unit, vm: NotesViewModel = viewModel()) {
    val notes by vm.notes.collectAsStateWithLifecycle()
    val state = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    val toast = rememberToast()
    val haptic = LocalHapticFeedback.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = Hz.Paper, scrimColor = Color(0x73140C06)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("저장 위치", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Hz.Ink, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(44.dp).clip(CircleShape).clickable {
                        scope.launch { state.hide() }.invokeOnCompletion { onDismiss(); onNew() }   // 시트가 내려간 뒤 새 화면으로
                    },
                    contentAlignment = Alignment.Center,
                ) { Text("＋", fontSize = 30.sp, color = Hz.Ink) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
                Text(c, style = hzStyle(18), color = Hz.Ink)
                Text(" $ko", fontSize = 13.sp, color = Hz.Ink2)
            }
            val L = notes.orEmpty()
            if (L.isEmpty()) Empty("아직 단어장이 없어요.\n오른쪽 위 ＋로 주제를 정해 만들어 보세요.")
            LazyColumn(Modifier.heightIn(max = 520.dp)) {
                items(L, key = { it.id }) { n ->
                    val on = c in n.cs
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                            val put = vm.store.toggle(n.id, c)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            toast(if (put) "$c → 📒 ${n.name}에 저장했어요" else "📒 ${n.name}에서 뺐어요")
                        }.padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NoteThumb(n.cs)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(n.name, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Hz.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${n.cs.size}자", fontSize = 12.sp, color = Hz.Ink2)
                        }
                        // 책갈피: 담겼으면 채워진 파란 모양
                        Box(
                            Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)).background(if (on) Hz.Bp else Color.Transparent)
                                .then(if (on) Modifier else Modifier.padding(1.dp).clip(RoundedCornerShape(6.dp)).background(Hz.Paper2).padding(2.dp).clip(RoundedCornerShape(5.dp)).background(Hz.Paper)),
                            contentAlignment = Alignment.Center,
                        ) { if (on) Text("✓", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color.White) }
                    }
                }
            }
        }
    }
}
