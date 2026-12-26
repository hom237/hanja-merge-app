package com.hanjamerge.app.notes

import com.hanjamerge.app.srs.Srs
import com.hanjamerge.app.srs.SrsCard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 단어장 하나 (화면에서 쓰는 모양) */
data class Note(val id: String, val name: String, val cs: List<String>, val newDay: Int?, val created: Long)

private fun NoteEntity.toNote() = Note(id, name, if (cs.isEmpty()) emptyList() else cs.split('|'), newDay, created)
private fun Note.toEntity() = NoteEntity(id, name, cs.joinToString("|"), newDay, created)

/** 학습 기록 전체: 글자 → (방식 → 카드). 바꿀 땐 새 묶음을 만듦(화면이 바뀐 걸 알아채게) */
class SrsMap(val m: Map<String, Map<String, SrsCard>>) {
    fun get(c: String, mode: String): SrsCard? = m[c]?.get(mode)
    fun all(c: String): List<SrsCard?> = listOf(get(c, "f"), get(c, "w"))
    fun with(c: String, mode: String, o: SrsCard) = SrsMap(m + (c to ((m[c] ?: emptyMap()) + (mode to o))))
}

/**
 * 단어장·학습 기록 저장소. 처음에 Room 에서 한 번 읽어 메모리에 두고,
 * 바꿀 땐 메모리(StateFlow)를 바로 바꾼 뒤 Room 에는 순서대로 뒤에서 씀 — 채점 직후 다음 카드를 바로 고를 수 있게.
 * 웹처럼 단어장 이름은 최대 20자.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NoteStore(private val dao: NoteDao, private val scope: CoroutineScope) {
    private val io = Dispatchers.IO.limitedParallelism(1)   // 쓰기 순서 지키기

    private val _notes = MutableStateFlow<List<Note>?>(null)
    /** null = 아직 읽는 중 */
    val notes: StateFlow<List<Note>?> = _notes.asStateFlow()

    private val _srs = MutableStateFlow(SrsMap(emptyMap()))
    val srs: StateFlow<SrsMap> = _srs.asStateFlow()

    /** 하루 새 글자 사용량: key(단어장 id + 방식) → (그날, 수) */
    private val _newUse = MutableStateFlow<Map<String, Pair<Long, Int>>>(emptyMap())
    val newUse: StateFlow<Map<String, Pair<Long, Int>>> = _newUse.asStateFlow()

    init {
        scope.launch(io) {
            val s = dao.srs()
            _srs.value = SrsMap(s.groupBy { it.c }.mapValues { (_, v) -> v.associate { it.m to it.card() } })
            _newUse.value = dao.newUse().associate { it.key to (it.day to it.count) }
            _notes.value = dao.notes().map { it.toNote() }   // 마지막에: 단어장이 보이면 기록도 다 읽은 것
        }
    }

    private fun write(block: suspend NoteDao.() -> Unit) { scope.launch(io) { dao.block() } }

    fun newUsed(noteId: String, m: String, now: Long): Int {
        val u = _newUse.value[noteId + m] ?: return 0
        return if (u.first == Srs.day(now)) u.second else 0
    }

    fun note(id: String): Note? = _notes.value?.firstOrNull { it.id == id }

    fun create(name: String, cs: List<String>): Note {
        val now = System.currentTimeMillis()
        val id = "n" + now.toString(36) + (0 until 3).map { "abcdefghijklmnopqrstuvwxyz0123456789".random() }.joinToString("")
        val n = Note(id, name.trim().take(20), cs, null, now)
        _notes.update { (it ?: emptyList()) + n }
        write { putNote(n.toEntity()) }
        return n
    }

    fun save(n0: Note) {
        val n = n0.copy(name = n0.name.trim().take(20))
        _notes.update { l -> l?.map { if (it.id == n.id) n else it } }
        write { putNote(n.toEntity()) }
    }

    fun delete(id: String) {
        _notes.update { l -> l?.filter { it.id != id } }
        write { deleteNote(id) }
    }

    /** 글자 하나를 단어장에 넣거나 뺌. 넣었으면 true */
    fun toggle(id: String, c: String): Boolean {
        val n = note(id) ?: return false
        val has = c in n.cs
        save(n.copy(cs = if (has) n.cs - c else n.cs + c))
        return !has
    }

    /** 채점: 새 글자였으면 하루 사용량도 하나 늘림 (웹 srUseNew + srGrade). 채점 뒤 카드(연습이라 그대로면 원래 카드) */
    fun grade(n: Note, c: String, m: String, g: Int, now: Long = System.currentTimeMillis()): SrsCard? {
        val o = _srs.value.get(c, m)
        if (o == null || o.q == 0) {
            val key = n.id + m
            val day = Srs.day(now)
            val u = _newUse.value[key]
            val e = NewUseEntity(key, day, if (u != null && u.first == day) u.second + 1 else 1)
            _newUse.update { it + (key to (e.day to e.count)) }
            write { putNewUse(e) }
        }
        val x = Srs.grade(o, g, now) ?: return o
        _srs.update { it.with(c, m, x) }
        write { putSrs(SrsEntity.of(c, m, x)) }
        return x
    }
}
