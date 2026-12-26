package com.hanjamerge.app.data

import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** assets/data 의 JSON → HanjaData (안드로이드 없이도 돌아서 JVM 테스트에서 씀) */
object HanjaParser {
    val json = Json { ignoreUnknownKeys = true }

    fun parse(hanjaJson: String, exwJson: String): HanjaData {
        val f = json.decodeFromString(HanjaFile.serializer(), hanjaJson)
        val exw = json.parseToJsonElement(exwJson).jsonObject.mapValues { (_, v) ->
            v.jsonArray.map { w ->
                val a = w.jsonArray
                ExampleWord(a[0].jsonPrimitive.content, a[1].jsonPrimitive.content, a[2].jsonPrimitive.content)
            }
        }
        return HanjaData(f.chars, f.stages, f.radGroups, exw)
    }

    fun parseKv(kvJson: String): Map<String, KvEntry> =
        json.decodeFromString(MapSerializer(String.serializer(), KvEntry.serializer()), kvJson)
}
