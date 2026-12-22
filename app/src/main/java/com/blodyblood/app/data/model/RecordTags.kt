package com.blodyblood.app.data.model

import org.json.JSONArray
import org.json.JSONObject

enum class MealTag(val label: String) {
    HOME_COOKED("家常餐"),
    DINING_OUT("聚餐外食"),
    CHEAT_MEAL("放纵餐"),
    SNACK("加餐"),
}

enum class RecordTagType(val label: String, val presetHint: String) {
    DIET("饮食", "如：米饭稍多"),
    MEDICATION("用药", "如：二甲双胍 500mg"),
    EXERCISE("运动", "如：快走 30 分钟"),
}

object GlucoseRecordTags {
    fun serialize(tags: Map<RecordTagType, String>): String {
        val array = JSONArray()
        tags.forEach { (type, detail) ->
            array.put(
                JSONObject()
                    .put("type", type.name)
                    .put("detail", detail),
            )
        }
        return array.toString()
    }

    fun deserialize(json: String): List<Pair<RecordTagType, String>> = runCatching {
        val array = JSONArray(json)
        buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val type = RecordTagType.entries.firstOrNull { it.name == item.optString("type") } ?: continue
                add(type to item.optString("detail"))
            }
        }
    }.getOrDefault(emptyList())
}
