package com.hanjamerge.app

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.hanjamerge.app.book.BookScreen
import com.hanjamerge.app.detail.DetailScreen
import com.hanjamerge.app.ui.theme.HanjaTheme
import com.hanjamerge.app.ui.theme.Hz

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // 화면을 상태 표시줄 밑까지 쓰되(안드로이드 15 기본), 상태 표시줄 아이콘은 어둡게 — 각 화면이 statusBarsPadding 으로 비켜 감
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Hz.Paper.toArgb(), Hz.Paper.toArgb()),
            navigationBarStyle = SystemBarStyle.light(Hz.Paper.toArgb(), Hz.Paper.toArgb()),
        )
        super.onCreate(savedInstanceState)
        val repo = (application as HanjaApp).repo
        setContent {
            HanjaTheme { AppNav(repo) }
        }
    }
}

/** 화면 이동: 도감 → 상세 (상세에서 재료·합성 한자를 누르면 상세가 겹겹이 쌓이고, 뒤로가기로 하나씩 돌아감) */
@Composable
private fun AppNav(repo: com.hanjamerge.app.data.HanjaRepository) {
    val nav = rememberNavController()
    val open: (String) -> Unit = { c -> nav.navigate("detail/${Uri.encode(c)}") }
    NavHost(
        navController = nav,
        startDestination = "book",
        enterTransition = { slideInHorizontally { it } },
        exitTransition = { slideOutHorizontally { -it / 4 } },
        popEnterTransition = { slideInHorizontally { -it / 4 } },
        popExitTransition = { slideOutHorizontally { it } },
    ) {
        composable("book") { BookScreen(onOpen = open) }
        composable("detail/{c}", arguments = listOf(navArgument("c") { type = NavType.StringType })) { e ->
            val c = Uri.decode(e.arguments?.getString("c").orEmpty())
            DetailScreen(c = c, repo = repo, onOpen = open, onBack = { nav.popBackStack() })
        }
    }
}
