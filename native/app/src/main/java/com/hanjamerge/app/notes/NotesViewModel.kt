package com.hanjamerge.app.notes

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hanjamerge.app.HanjaApp
import com.hanjamerge.app.data.HanjaData
import com.hanjamerge.app.srs.Pools
import com.hanjamerge.app.srs.Srs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 단어장 화면들이 같이 쓰는 ViewModel: 데이터·단어장·학습 기록 + 30초마다 '지금' 시각(학습 카드가 때가 되면 숫자가 바뀌게) */
class NotesViewModel(app: Application) : AndroidViewModel(app) {
    private val happ = app as HanjaApp
    val store: NoteStore = happ.notes
    val game = happ.game
    val data: StateFlow<HanjaData?> = happ.repo.data
    val notes = store.notes
    val srs = store.srs
    val newUse = store.newUse
    val kv = happ.repo.kv
    /** 손글씨: 획 비교(획 데이터를 다 읽으면 생김) · ML Kit · 손글씨 기록 */
    val inkMatch = happ.inkMatch
    val recognizer = happ.recognizer
    val inkLog = happ.inkLog

    private val _now = MutableStateFlow(System.currentTimeMillis())
    val now: StateFlow<Long> = _now.asStateFlow()

    init {
        viewModelScope.launch { while (true) { delay(30_000); _now.value = System.currentTimeMillis() } }
    }

    fun refreshNow() { _now.value = System.currentTimeMillis() }

    /** 오늘 볼 맞히기 카드 묶음 */
    fun pools(n: Note, m: String = "f", now: Long = System.currentTimeMillis()): Pools {
        val s = srs.value
        return Srs.pools(n.cs, { s.get(it, m) }, n.newDay, store.newUsed(n.id, m, now), now)
    }

    /** 복습할 때가 된 글자 수 (단어장 목록의 '복습 k') */
    fun dueCount(n: Note, now: Long): Int {
        val s = srs.value
        return n.cs.count { c -> listOf("f", "w").any { m -> s.get(c, m)?.let { it.q != 0 && it.d <= now } == true } }
    }

    /** 잘 모르는 글자가 위로 (웹 srSort) */
    fun weakFirst(cs: List<String>, now: Long): List<String> {
        val s = srs.value
        return cs.sortedBy { Srs.know(s.all(it), now) }
    }

}
