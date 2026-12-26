package com.hanjamerge.app.ink

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import com.google.mlkit.vision.digitalink.recognition.RecognitionContext
import com.google.mlkit.vision.digitalink.recognition.WritingArea
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

/** 쓴 점 하나: x·y 는 쓰기 칸 기준 0~1, t 는 시각(ms, ML Kit 용) */
data class InkPoint(val x: Float, val y: Float, val t: Long)

/**
 * Google ML Kit Digital Ink 손글씨 인식 (웹 MLK + plugins/digital-ink 를 네이티브로).
 * 무슨 글자인지 후보만 알려 주고, 획수·획순 채점은 [InkMatch] 가 함. 모델(일본어, 약 20MB)은 처음 한 번 내려받은 뒤 오프라인.
 */
class Recognizer(private val scope: CoroutineScope) {
    enum class State { CHECK, NONE, DL, READY, FAIL }

    private val _state = MutableStateFlow(State.CHECK)
    val state: StateFlow<State> = _state.asStateFlow()

    /** '나중에'를 누르면 앱을 다시 켤 때까지 쓰기 칸 위 안내를 안 보임 (웹 mlkLater) */
    var later = false

    private val manager = RemoteModelManager.getInstance()
    private val model: DigitalInkRecognitionModel by lazy {
        DigitalInkRecognitionModel.builder(DigitalInkRecognitionModelIdentifier.fromLanguageTag("ja")!!).build()
    }
    private var client: DigitalInkRecognizer? = null
    private val lock = Mutex()

    init { scope.launch { check() } }

    suspend fun check() {
        _state.value = try { if (manager.isModelDownloaded(model).await() == true) State.READY else State.NONE } catch (e: Exception) { State.FAIL }
    }

    /** 모델 받기. 받았으면 true (화면을 떠나도 앱 범위에서 계속 받음) */
    suspend fun download(): Boolean {
        if (_state.value == State.DL) return false
        _state.value = State.DL
        return scope.async {
            try {
                manager.download(model, DownloadConditions.Builder().build()).await()
                _state.value = State.READY; true
            } catch (e: Exception) { _state.value = State.NONE; false }
        }.await()
    }

    suspend fun delete() {
        lock.withLock { client?.close(); client = null }
        try { manager.deleteDownloadedModel(model).await() } catch (_: Exception) {}
        check()
    }

    /**
     * 후보 글자들 (한 글자이고 known 이 아는 것만, 순서대로). 쓰기 칸 한 변 size(px) 를 writing area 로 넘김.
     * 모델이 없거나 실패하면 null → 부르는 쪽이 옛 획 비교로 대신.
     */
    suspend fun cands(strokes: List<List<InkPoint>>, size: Float, known: (String) -> Boolean): List<String>? {
        if (_state.value != State.READY || strokes.isEmpty()) return null
        return try {
            val ink = Ink.builder().apply {
                strokes.filter { it.isNotEmpty() }.forEach { st ->
                    addStroke(Ink.Stroke.builder().apply { st.forEach { p -> addPoint(Ink.Point.create(p.x * size, p.y * size, p.t)) } }.build())
                }
            }.build()
            val ctx = RecognitionContext.builder().setPreContext("").setWritingArea(WritingArea(size, size)).build()
            val rec = lock.withLock { client ?: DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(model).build()).also { client = it } }
            val res = rec.recognize(ink, ctx).await()
            val out = ArrayList<String>()
            res.candidates.forEach { c ->
                val t = c.text.trim()
                if (t.codePointCount(0, t.length) == 1 && known(t) && t !in out) out.add(t)
            }
            out
        } catch (e: Exception) {
            check(); null
        }
    }
}
