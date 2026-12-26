package com.hanjamerge.app.book

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.bookStore by preferencesDataStore(name = "book")

/** 도감 설정: 정렬(단계별/부수별)과 접어 둔 묶음 (웹 S.bookSort·S.bookFoldStg·S.bookFold) */
class BookPrefs(private val context: Context) {
    private val kSort = stringPreferencesKey("sort")
    private val kFoldStg = stringSetPreferencesKey("foldStg")
    private val kFoldRad = stringSetPreferencesKey("foldRad")

    val sort: Flow<String> = context.bookStore.data.map { it[kSort] ?: "stg" }
    val foldStg: Flow<Set<String>> = context.bookStore.data.map { it[kFoldStg] ?: emptySet() }
    val foldRad: Flow<Set<String>> = context.bookStore.data.map { it[kFoldRad] ?: emptySet() }

    suspend fun setSort(v: String) = context.bookStore.edit { it[kSort] = v }
    suspend fun toggleStg(i: Int) = toggle(kFoldStg, i.toString())
    suspend fun toggleRad(r: String) = toggle(kFoldRad, r)

    private suspend fun toggle(k: androidx.datastore.preferences.core.Preferences.Key<Set<String>>, v: String) =
        context.bookStore.edit { p -> val s = p[k] ?: emptySet(); p[k] = if (v in s) s - v else s + v }
}
