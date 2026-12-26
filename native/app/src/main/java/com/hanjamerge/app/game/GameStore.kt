package com.hanjamerge.app.game

import android.content.Context
import com.hanjamerge.app.data.HanjaRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 게임 기록 (가진 한자·단계·보드 카드·힌트): filesDir/game.json 한 파일 (웹 localStorage 'hanja-merge-v1' 과 같은 모양).
 * 메모리의 StateFlow 를 바로 바꾸고 파일엔 순서대로 씀.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GameStore(ctx: Context, private val scope: CoroutineScope, repo: HanjaRepository) {
    private val file = File(ctx.filesDir, "game.json")
    private val tmp = File(ctx.filesDir, "game.json.tmp")
    private val io = Dispatchers.IO.limitedParallelism(1)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _rules = MutableStateFlow<Rules?>(null)
    val rules: StateFlow<Rules?> = _rules.asStateFlow()
    private val _s = MutableStateFlow<GameSave?>(null)
    /** 지금 기록 (데이터를 다 읽기 전엔 null) */
    val s: StateFlow<GameSave?> = _s.asStateFlow()

    init {
        scope.launch(Dispatchers.Default) {
            val d = repo.data.filterNotNull().first()
            val r = Rules(d)
            val loaded = withIo { try { json.decodeFromString(GameSave.serializer(), file.readText()) } catch (_: Exception) { null } }
            _rules.value = r
            _s.value = r.normalize(loaded?.takeIf { it.v == 2 } ?: r.fresh())
        }
    }

    // ── 화면 사이에 넘기는 일 (저장 안 함) ──
    /** 보드에 꺼낼 글자들 (상세의 「보드에 꺼내기」·한자 쓰기의 초록 도면) — 보드 화면이 받아서 꺼냄 */
    val pendingAdd = MutableStateFlow<List<String>>(emptyList())
    /** 힌트의 「두 글자 보드에 꺼내기」 */
    val pendingSpawn = MutableStateFlow(false)
    /** 새 한자 해설을 닫고 보드로 돌아오면 보여 줄 단계 해방 · 힌트 알림 */
    val pendingUnlock = MutableStateFlow<List<Int>>(emptyList())
    val pendingNote = MutableStateFlow<Rules.Note?>(null)
    /** 보드로 돌아오면 띄울 안내 한 줄 */
    val pendingToast = MutableStateFlow<String?>(null)

    fun requestAdd(c: String) { pendingAdd.update { it + c } }

    private suspend fun <T> withIo(f: () -> T): T = kotlinx.coroutines.withContext(io) { f() }

    /** 기록 바꾸기 (메모리 즉시 + 파일) */
    fun update(f: (GameSave) -> GameSave) {
        _s.update { it?.let(f) }
        val snap = _s.value ?: return
        scope.launch(io) {
            try { tmp.writeText(json.encodeToString(GameSave.serializer(), snap)); tmp.renameTo(file) } catch (_: Exception) {}
        }
    }
}
