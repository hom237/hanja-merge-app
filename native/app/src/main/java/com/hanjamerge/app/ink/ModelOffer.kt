package com.hanjamerge.app.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hanjamerge.app.ui.components.rememberToast
import com.hanjamerge.app.ui.theme.Hz
import kotlinx.coroutines.launch

/** 쓰기 칸 위 안내 한 줄 (웹 mlkOffer): 모델을 아직 안 받았을 때만 · '나중에' = 앱을 다시 켤 때까지 안 보임 */
@Composable
fun ModelOffer(rec: Recognizer, width: Dp) {
    val st by rec.state.collectAsStateWithLifecycle()
    var hidden by remember { mutableStateOf(rec.later) }
    val scope = rememberCoroutineScope()
    val toast = rememberToast()
    if (hidden || (st != Recognizer.State.NONE && st != Recognizer.State.DL)) return
    val dl = st == Recognizer.State.DL
    Row(
        Modifier.widthIn(max = width).fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFE3EBF3))
            .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(if (dl) "받는 중… 잠시만요" else "🧠 더 정확한 손글씨 인식을 받을까요?", fontSize = 12.5.sp, color = Hz.Ink, lineHeight = 17.sp)
            if (!dl) Text("약 20MB · 한 번만 · 와이파이에서 받는 걸 추천해요", fontSize = 11.sp, color = Hz.Ink2)
        }
        if (!dl) {
            Text(
                "받기", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White,
                modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(Hz.Bp).clickable {
                    toast("📥 손글씨 인식 모델을 받고 있어요…")
                    scope.launch {
                        toast(if (rec.download()) "✓ 다 받았어요 · 이제 쓴 글자를 더 정확하게 알아봐요" else "모델을 받지 못했어요 · 인터넷 연결을 확인하고 설정에서 다시 받아 주세요")
                    }
                }.padding(horizontal = 10.dp, vertical = 6.dp),
            )
            Text(
                "나중에", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Hz.Ink2,
                modifier = Modifier.clip(RoundedCornerShape(9.dp)).clickable { rec.later = true; hidden = true }.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}
