package com.hanjamerge.app

import android.app.Application
import com.hanjamerge.app.data.HanjaRepository
import com.hanjamerge.app.notes.NoteDb
import com.hanjamerge.app.notes.NoteStore
import com.hanjamerge.app.game.GameStore
import com.hanjamerge.app.game.Haptic
import com.hanjamerge.app.ink.InkLog
import com.hanjamerge.app.ink.InkMatch
import com.hanjamerge.app.ink.Recognizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.SupervisorJob

class HanjaApp : Application() {
    val appScope = CoroutineScope(SupervisorJob())
    val repo: HanjaRepository by lazy { HanjaRepository(assets, appScope) }
    /** 단어장·학습 기록 (Room) */
    val notes: NoteStore by lazy { NoteStore(NoteDb.create(this).dao(), appScope) }
    /** 손글씨: ML Kit 인식 · 손글씨 기록 · 획 비교(획 데이터를 다 읽으면 만들어짐) */
    val recognizer: Recognizer by lazy { Recognizer(appScope) }
    val inkLog: InkLog by lazy { InkLog(this, appScope) }
    /** 합성 게임 기록 · 진동 */
    val game: GameStore by lazy { GameStore(this, appScope, repo) }
    val haptic: Haptic by lazy { Haptic(this) }
    val inkMatch: StateFlow<InkMatch?> by lazy {
        combine(repo.data, repo.kv) { d, k -> if (d != null && k != null) InkMatch(d, k) else null }
            .flowOn(Dispatchers.Default)
            .stateIn(appScope, SharingStarted.Eagerly, null)
    }

    override fun onCreate() {
        super.onCreate()
        repo   // 앱이 뜨자마자 데이터 읽기 시작
        notes
        recognizer
        game
    }
}
