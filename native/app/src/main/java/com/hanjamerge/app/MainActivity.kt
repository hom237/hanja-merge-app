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
import com.hanjamerge.app.game.BoardScreen
import com.hanjamerge.app.game.WriterScreen
import com.hanjamerge.app.detail.DetailScreen
import com.hanjamerge.app.notes.EditCharsScreen
import com.hanjamerge.app.notes.NewNoteScreen
import com.hanjamerge.app.notes.NoteScreen
import com.hanjamerge.app.notes.NoteSettingsScreen
import com.hanjamerge.app.notes.NotesListScreen
import com.hanjamerge.app.notes.PickCharsScreen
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
        val app = application as HanjaApp
        val repo = app.repo
        setContent {
            HanjaTheme { AppNav(repo) }
        }
    }
}

/** 화면 이동: 합성 보드(시작) → 도감 · 한자 쓰기 · 단어장 / 보드·도감 → 상세 (상세에서 재료·합성 한자를 누르면 상세가 겹겹이 쌓이고, 뒤로가기로 하나씩 돌아감) · 도감 → 단어장 */
@Composable
private fun AppNav(repo: com.hanjamerge.app.data.HanjaRepository) {
    val nav = rememberNavController()
    val game = (androidx.compose.ui.platform.LocalContext.current.applicationContext as HanjaApp).game
    val open: (String) -> Unit = { c -> nav.navigate("detail/${Uri.encode(c)}") }
    NavHost(
        navController = nav,
        startDestination = "board",
        enterTransition = { slideInHorizontally { it } },
        exitTransition = { slideOutHorizontally { -it / 4 } },
        popEnterTransition = { slideInHorizontally { -it / 4 } },
        popExitTransition = { slideOutHorizontally { it } },
    ) {
        composable("board") {
            BoardScreen(
                onBook = { nav.navigate("book") },
                onNotes = { nav.navigate("notes") },
                onWrite = { nav.navigate("write") },
                onDetail = { c, m -> nav.navigate("detail/${Uri.encode(c)}?m=$m") },
            )
        }
        composable("write") { WriterScreen(onBack = { nav.popBackStack() }) }
        composable("book") { BookScreen(onOpen = open, onNotes = { nav.navigate("notes") }, onBack = { nav.popBackStack() }) }
        composable(
            "detail/{c}?m={m}",
            arguments = listOf(navArgument("c") { type = NavType.StringType }, navArgument("m") { type = NavType.StringType; defaultValue = "book" }),
        ) { e ->
            val c = Uri.decode(e.arguments?.getString("c").orEmpty())
            DetailScreen(
                c = c, repo = repo, onOpen = open, onBack = { nav.popBackStack() },
                onNewNote = { ch -> nav.navigate("notes/new?pre=${Uri.encode(ch)}") },
                mode = e.arguments?.getString("m") ?: "book",
                onOut = { ch -> game.requestAdd(ch); nav.popBackStack("board", inclusive = false) },
            )
        }

        // ── 단어장: 고르기 → 단어장 하나(목록·맞히기) → 설정 / 더 담기 / 한자 빼기 ──
        composable("notes") {
            NotesListScreen(
                onBack = { nav.popBackStack() },
                onOpen = { id -> nav.navigate("note/$id") },
                onNew = { nav.navigate("notes/new") },
            )
        }
        composable("notes/new?pre={pre}", arguments = listOf(navArgument("pre") { type = NavType.StringType; nullable = true; defaultValue = null })) { e ->
            val pre = e.arguments?.getString("pre")?.let(Uri::decode)
            NewNoteScreen(
                pre = pre,
                onBack = { nav.popBackStack() },
                onMade = { n ->
                    // 상세에서 왔으면 상세로 돌아가고, 단어장 고르기에서 왔으면 새 단어장 목록으로
                    if (pre != null) nav.popBackStack()
                    else nav.navigate("note/${n.id}") { popUpTo("notes") }
                },
            )
        }
        composable("note/{id}") { e ->
            val id = e.arguments?.getString("id").orEmpty()
            NoteScreen(
                id = id,
                onBack = { nav.popBackStack() },
                onOpenChar = open,
                onSettings = { nav.navigate("note/$id/settings") },
                onPick = { nav.navigate("note/$id/pick") },
            )
        }
        composable("note/{id}/pick") { e ->
            PickCharsScreen(e.arguments?.getString("id").orEmpty(), onDone = { nav.popBackStack() })
        }
        composable("note/{id}/settings") { e ->
            val id = e.arguments?.getString("id").orEmpty()
            NoteSettingsScreen(
                id = id,
                onBack = { nav.popBackStack() },
                onEdit = { nav.navigate("note/$id/edit") { popUpTo("note/{id}") } },
                onDeleted = { nav.popBackStack("notes", inclusive = false) },
            )
        }
        composable("note/{id}/edit") { e ->
            EditCharsScreen(e.arguments?.getString("id").orEmpty(), onDone = { nav.popBackStack() })
        }
    }
}
