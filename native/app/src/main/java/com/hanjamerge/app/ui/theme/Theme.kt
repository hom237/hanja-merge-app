package com.hanjamerge.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.hanjamerge.app.R

/** 게임 톤 색 (web/style.css :root 와 같음) */
object Hz {
    val Paper = Color(0xFFF4ECDC)
    val Paper2 = Color(0xFFE6D8BD)
    val Ink = Color(0xFF2B1D12)
    val Ink2 = Color(0xFF6E5946)
    val Seal = Color(0xFFB8382B)
    val Bp = Color(0xFF1F4F7A)
    val Gold = Color(0xFFD39B1C)
    val Mean = Color(0xFF2F6F8F)   // 뜻 부품
    val Snd = Color(0xFFB8382B)    // 소리 부품
    val Card = Color(0xFFFFFAF0)
    val CardComp = Color(0xFFFFF4E2)
    val SortBg = Color(0xFFECE0C6)
    val WhyBg = Color(0xFFFFF8E8)
    val UsesBg = Color(0xFFEEF3F8)
    val Fig = Color(0xFFFFFDF7)
    val Dash = Color(0xFFD9C9A8)
    val PartAlt = Color(0xFFC0602B)  // 뜻·소리 구분이 없을 때 두 번째 부품 색
}

/** 한자·가나용 글꼴: 앱에 넣은 Noto Serif JP (오프라인에서도 신자체로) — scripts/native-font.py 로 만듦 */
val HanjaFont = FontFamily(
    Font(R.font.noto_serif_jp_medium, FontWeight.Medium),
    Font(R.font.noto_serif_jp_black, FontWeight.Black),
)

@Composable
fun HanjaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Hz.Bp,
            onPrimary = Color.White,
            secondary = Hz.Seal,
            background = Hz.Paper,
            onBackground = Hz.Ink,
            surface = Hz.Paper,
            onSurface = Hz.Ink,
            onSurfaceVariant = Hz.Ink2,
            outline = Hz.Paper2,
        ),
        content = content,
    )
}
