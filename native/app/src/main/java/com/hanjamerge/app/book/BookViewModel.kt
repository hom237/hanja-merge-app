package com.hanjamerge.app.book

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hanjamerge.app.HanjaApp
import com.hanjamerge.app.data.HanjaData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BookViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as HanjaApp).repo
    private val prefs = BookPrefs(app)

    val data: StateFlow<HanjaData?> = repo.data
    val error: StateFlow<String?> = repo.error

    val query = MutableStateFlow("")
    val sort: StateFlow<String> = prefs.sort.stateIn(viewModelScope, SharingStarted.Eagerly, "stg")
    val foldStg: StateFlow<Set<Int>> = prefs.foldStg.map { s -> s.mapNotNull { it.toIntOrNull() }.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val foldRad: StateFlow<Set<String>> = prefs.foldRad.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private var searcher: Pair<HanjaData, BookSearch>? = null
    private fun searcherFor(d: HanjaData): BookSearch =
        searcher?.takeIf { it.first === d }?.second ?: BookSearch(d).also { searcher = d to it }

    /** 검색 결과 (빈 검색어면 null) + 묶음 제목 */
    val result: StateFlow<Pair<BookSearch.Result, String>?> = combine(repo.data, query) { d, q ->
        if (d == null) null
        else {
            val s = searcherFor(d)
            s.search(q)?.let { r -> r to (if (r.sub.isNotEmpty()) s.subTitle(r) else "") }
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setQuery(q: String) { query.value = q }
    fun setSort(v: String) { viewModelScope.launch { prefs.setSort(v) } }
    fun toggleStage(i: Int) { viewModelScope.launch { prefs.toggleStg(i) } }
    fun toggleRad(r: String) { viewModelScope.launch { prefs.toggleRad(r) } }
}
