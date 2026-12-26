package com.hanjamerge.app.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hanjamerge.app.ui.theme.Hz

/** 짧은 알림 (웹 toast 대신 안드로이드 Toast) */
@Composable
fun rememberToast(): (String) -> Unit {
    val ctx = LocalContext.current
    return remember(ctx) { { msg: String -> Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() } }
}

/** 화면 위 줄: ‹ 뒤로 · 제목 · 오른쪽 버튼들 (웹 .dlg-h + .nBack) */
@Composable
fun PageTop(title: String, onBack: (() -> Unit)?, sub: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 10.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Box(
                Modifier.size(width = 36.dp, height = 34.dp).clip(RoundedCornerShape(10.dp)).background(Hz.SortBg).clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { Text("‹", fontSize = 22.sp, color = Hz.Ink) }
            Spacer(Modifier.width(10.dp))
        }
        Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Hz.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (sub != null) Text(" $sub", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Hz.Ink2, modifier = Modifier.padding(bottom = 2.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

/** 둥근 아이콘 버튼 (＋ · ⚙ 등) */
@Composable
fun IconBtn(label: String, onClick: () -> Unit, bg: Color = Color.Transparent, fg: Color = Hz.Ink, size: Int = 26) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, fontSize = size.sp, color = fg) }
}

/** 큰 버튼: primary = 빨강(seal) 또는 파랑, ghost = 테두리 */
@Composable
fun Btn(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = true, color: Color = Hz.Seal, enabled: Boolean = true) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .clip(shape)
            .then(if (primary) Modifier.background(if (enabled) color else color.copy(alpha = .4f)) else Modifier.border(1.5.dp, Hz.Ink2, shape))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = if (primary) Color.White else Hz.Ink) }
}

/** 입력 칸 (종이 바탕, 초점이면 파란 테두리) */
@Composable
fun Field(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, big: Boolean = false, error: Boolean = false, onDone: () -> Unit = {}, leading: String? = null) {
    var focused by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(fontSize = if (big) 16.sp else 15.sp, fontWeight = if (big) FontWeight.Bold else FontWeight.Normal, color = Hz.Ink),
        cursorBrush = SolidColor(Hz.Bp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus(); onDone() }),
        modifier = modifier.onFocusChanged { focused = it.isFocused },
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Hz.Fig)
                    .border(2.dp, when { error -> Hz.Seal; focused -> Hz.Bp; else -> Hz.Paper2 }, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leading != null) Text(leading, fontSize = 14.sp, modifier = Modifier.padding(end = 8.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, fontSize = if (big) 16.sp else 15.sp, color = Hz.Ink2.copy(alpha = .6f), maxLines = 1)
                    inner()
                }
                if (value.isNotEmpty() && leading != null) {
                    Text("✕", fontSize = 14.sp, color = Hz.Ink2, modifier = Modifier.clip(CircleShape).clickable { onChange("") }.padding(horizontal = 6.dp))
                }
            }
        },
    )
}
