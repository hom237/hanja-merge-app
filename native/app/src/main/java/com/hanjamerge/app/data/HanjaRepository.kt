package com.hanjamerge.app.data

import android.content.res.AssetManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 앱 시작 때 assets 의 JSON 을 한 번 읽어 둠. 획 데이터(kv.json, 약 2.5MB)는 글자 데이터 다음에 따로 읽음.
 */
class HanjaRepository(private val assets: AssetManager, scope: CoroutineScope) {
    private val _data = MutableStateFlow<HanjaData?>(null)
    val data: StateFlow<HanjaData?> = _data.asStateFlow()

    private val _kv = MutableStateFlow<Map<String, KvEntry>?>(null)
    val kv: StateFlow<Map<String, KvEntry>?> = _kv.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            try {
                _data.value = HanjaParser.parse(read("data/hanja.json"), read("data/exw.json"))
                _kv.value = HanjaParser.parseKv(read("data/kv.json"))
            } catch (e: Exception) {
                _error.value = e.message ?: e.toString()
            }
        }
    }

    private fun read(path: String): String = assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
}
