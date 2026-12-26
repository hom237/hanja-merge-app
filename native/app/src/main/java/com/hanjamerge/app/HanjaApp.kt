package com.hanjamerge.app

import android.app.Application
import com.hanjamerge.app.data.HanjaRepository
import com.hanjamerge.app.notes.NoteDb
import com.hanjamerge.app.notes.NoteStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

class HanjaApp : Application() {
    val appScope = CoroutineScope(SupervisorJob())
    val repo: HanjaRepository by lazy { HanjaRepository(assets, appScope) }
    /** 단어장·학습 기록 (Room) */
    val notes: NoteStore by lazy { NoteStore(NoteDb.create(this).dao(), appScope) }

    override fun onCreate() {
        super.onCreate()
        repo   // 앱이 뜨자마자 데이터 읽기 시작
        notes
    }
}
