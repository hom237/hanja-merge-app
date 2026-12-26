package com.hanjamerge.app.ink

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
import kotlin.math.max

/**
 * ✍️ 손글씨 기록 (웹 window.INK 와 같은 모양): 써 보기에서 제출한 획을 폰에만 모아 둠 — 채점 기준을 실제 손글씨로 맞추려고.
 * 항목 {t, c 정답 글자, ok, k 판정 종류, s 획 좌표(0~1, 획당 최대 48점, [x, y, 첫 점부터 ms]), by ml/old, ml 후보 5개, u 이의}
 * 최근 600개, filesDir/ink.json. 설정에서 hanja-ink-날짜.json 으로 내보내기(공유).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class InkLog(private val ctx: Context, private val scope: CoroutineScope) {
    private val file = File(ctx.filesDir, "ink.json")
    private val io = Dispatchers.IO.limitedParallelism(1)
    private var items: MutableList<JsonObject> = ArrayList()
    private val _count = MutableStateFlow(0)
    val count: StateFlow<Int> = _count.asStateFlow()

    init {
        scope.launch(io) {
            items = try { Json.parseToJsonElement(file.readText()).jsonArray.map { it.jsonObject }.toMutableList() } catch (_: Exception) { ArrayList() }
            _count.value = items.size
        }
    }

    private fun persist() {
        val snap = JsonArray(items.toList())
        _count.value = snap.size
        scope.launch(io) { try { file.writeText(snap.toString()) } catch (_: Exception) {} }
    }

    private fun r3(v: Float) = Math.round(v * 1000) / 1000.0

    /** 기록 하나 남기고 그 시각(t)을 돌려줌 */
    @Synchronized
    fun add(c: String, strokes: List<List<InkPoint>>, kind: String, by: String, ml: List<String>?): Long {
        val t = System.currentTimeMillis()
        val t0 = strokes.firstOrNull()?.firstOrNull()?.t ?: 0L
        val o = buildJsonObject {
            put("t", t); put("c", c); put("ok", if (kind == "ok") 1 else 0); put("k", kind)
            put("s", buildJsonArray {
                strokes.forEach { q ->
                    val step = max(1, ceil(q.size / 48.0).toInt())
                    add(buildJsonArray {
                        q.forEachIndexed { i, p ->
                            if (i % step == 0 || i == q.size - 1) add(buildJsonArray { add(JsonPrimitive(r3(p.x))); add(JsonPrimitive(r3(p.y))); add(JsonPrimitive(p.t - t0)) })
                        }
                    })
                }
            })
            put("by", by)
            if (ml != null) put("ml", ml.take(5).joinToString(""))
        }
        items.add(o)
        while (items.size > MAX) items.removeAt(0)
        persist()
        return t
    }

    /** u=1: 사용자가 채점 결과에 동의 안 함 */
    @Synchronized
    fun mark(t: Long) {
        val i = items.indexOfFirst { it["t"]?.jsonPrimitive?.long == t }
        if (i < 0) return
        items[i] = JsonObject(items[i] + ("u" to JsonPrimitive(1)))
        persist()
    }

    /** 공유 창으로 내보내기. 기록이 없으면 false */
    fun export(): Boolean {
        val snap = synchronized(this) { items.toList() }
        if (snap.isEmpty()) return false
        val nm = "hanja-ink-${LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)}.json"
        val txt = buildJsonObject {
            put("app", "hanja-merge"); put("v", 1); put("at", java.time.Instant.now().toString()); put("n", snap.size)
            put("native", true); put("items", JsonArray(snap))
        }.toString()
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, nm).apply { writeText(txt) }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "한자 합성 손글씨 기록")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, "손글씨 기록 보내기").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }

    companion object { const val MAX = 600 }
}
