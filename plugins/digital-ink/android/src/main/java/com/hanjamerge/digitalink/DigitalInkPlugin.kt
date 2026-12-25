package com.hanjamerge.digitalink

import com.getcapacitor.JSArray
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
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
import org.json.JSONArray

/**
 * 한자 합성 — Google ML Kit Digital Ink 손글씨 인식.
 * JS: Capacitor.Plugins.DigitalInk
 *  - status({lang})                → {downloaded}
 *  - download({lang, wifiOnly})    → 모델(약 20MB)을 처음 한 번 내려받음
 *  - recognize({lang, strokes, width, height}) → {candidates:[{text, score?}]}
 *      strokes = [[[x, y, t?], ...], ...]  (x·y는 쓰기 칸 픽셀, t는 ms)
 * 인식은 폰 안에서 오프라인으로 돎. 무슨 글자인지만 알려 주고, 획순·획수 채점은 게임 코드가 함.
 */
@CapacitorPlugin(name = "DigitalInk")
class DigitalInkPlugin : Plugin() {

    private val models = RemoteModelManager.getInstance()
    private var recognizer: DigitalInkRecognizer? = null
    private var recognizerLang: String? = null

    private fun modelFor(call: PluginCall): DigitalInkRecognitionModel? {
        val lang = call.getString("lang") ?: "ja"
        val id = try {
            DigitalInkRecognitionModelIdentifier.fromLanguageTag(lang)
        } catch (e: Exception) {
            null
        } ?: run {
            call.reject("지원하지 않는 언어예요: $lang", "UNSUPPORTED")
            return null
        }
        return DigitalInkRecognitionModel.builder(id).build()
    }

    @PluginMethod
    fun status(call: PluginCall) {
        val model = modelFor(call) ?: return
        models.isModelDownloaded(model)
            .addOnSuccessListener { ok -> call.resolve(JSObject().put("downloaded", ok == true)) }
            .addOnFailureListener { e -> call.reject(e.message ?: "status failed", "STATUS", e) }
    }

    @PluginMethod
    fun download(call: PluginCall) {
        val model = modelFor(call) ?: return
        val cond = DownloadConditions.Builder().apply {
            if (call.getBoolean("wifiOnly", false) == true) requireWifi()
        }.build()
        models.download(model, cond)
            .addOnSuccessListener { call.resolve(JSObject().put("downloaded", true)) }
            .addOnFailureListener { e -> call.reject(e.message ?: "download failed", "DOWNLOAD", e) }
    }

    @PluginMethod
    fun deleteModel(call: PluginCall) {
        val model = modelFor(call) ?: return
        closeRecognizer()
        models.deleteDownloadedModel(model)
            .addOnSuccessListener { call.resolve() }
            .addOnFailureListener { e -> call.reject(e.message ?: "delete failed", "DELETE", e) }
    }

    @PluginMethod
    fun recognize(call: PluginCall) {
        val lang = call.getString("lang") ?: "ja"
        val model = modelFor(call) ?: return
        val ink = try {
            buildInk(call.getArray("strokes") ?: JSArray())
        } catch (e: Exception) {
            call.reject("획 데이터를 읽지 못했어요: ${e.message}", "BAD_INPUT", e)
            return
        }
        if (ink.strokes.isEmpty()) {
            call.resolve(JSObject().put("candidates", JSArray()))
            return
        }
        val width = call.getFloat("width") ?: 0f
        val height = call.getFloat("height") ?: 0f
        val ctx = RecognitionContext.builder().setPreContext("").apply {
            if (width > 0f && height > 0f) setWritingArea(WritingArea(width, height))
        }.build()

        models.isModelDownloaded(model)
            .addOnSuccessListener { ok ->
                if (ok != true) {
                    call.reject("인식 모델을 아직 안 받았어요", "NO_MODEL")
                    return@addOnSuccessListener
                }
                val rec = recognizerFor(lang, model)
                rec.recognize(ink, ctx)
                    .addOnSuccessListener { result ->
                        val list = JSArray()
                        result.candidates.forEach { c ->
                            val o = JSObject().put("text", c.text)
                            c.score?.let { o.put("score", it.toDouble()) }
                            list.put(o)
                        }
                        call.resolve(JSObject().put("candidates", list))
                    }
                    .addOnFailureListener { e -> call.reject(e.message ?: "recognize failed", "RECOGNIZE", e) }
            }
            .addOnFailureListener { e -> call.reject(e.message ?: "status failed", "STATUS", e) }
    }

    private fun recognizerFor(lang: String, model: DigitalInkRecognitionModel): DigitalInkRecognizer {
        recognizer?.let { if (recognizerLang == lang) return it }
        closeRecognizer()
        return DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(model).build()).also {
            recognizer = it
            recognizerLang = lang
        }
    }

    private fun buildInk(strokes: JSONArray): Ink {
        val ink = Ink.builder()
        for (i in 0 until strokes.length()) {
            val pts = strokes.getJSONArray(i)
            if (pts.length() == 0) continue
            val stroke = Ink.Stroke.builder()
            for (j in 0 until pts.length()) {
                val p = pts.getJSONArray(j)
                val x = p.getDouble(0).toFloat()
                val y = p.getDouble(1).toFloat()
                if (p.length() > 2 && !p.isNull(2)) stroke.addPoint(Ink.Point.create(x, y, p.getLong(2)))
                else stroke.addPoint(Ink.Point.create(x, y))
            }
            ink.addStroke(stroke.build())
        }
        return ink.build()
    }

    private fun closeRecognizer() {
        recognizer?.close()
        recognizer = null
        recognizerLang = null
    }

    override fun handleOnDestroy() {
        closeRecognizer()
        super.handleOnDestroy()
    }
}
