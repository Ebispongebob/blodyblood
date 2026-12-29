package com.blodyblood.app.data.model

enum class TargetType {
    FASTING,
    POST_MEAL,
}

// Room、备份和提醒导航都以枚举名作为稳定 ID。已发布的名称不得重用或重命名。
enum class Period(
    val timeLabel: String,
    val targetType: TargetType,
    val isLegacy: Boolean = false,
) {
    FASTING("空腹", TargetType.FASTING),
    AFTER_BREAKFAST("早餐后", TargetType.POST_MEAL),
    AFTER_LUNCH("午餐后", TargetType.POST_MEAL),
    AFTERNOON_SNACK("下午加餐", TargetType.POST_MEAL),
    AFTER_DINNER("晚餐后", TargetType.POST_MEAL),
    EVENING_SNACK("晚上加餐", TargetType.POST_MEAL),
    BEDTIME("睡前", TargetType.FASTING),
    DAWN("凌晨", TargetType.FASTING),

    // 老记录和提醒保留原意与原目标，数据库无需改写。
    BEFORE_LUNCH("午餐前", TargetType.FASTING, isLegacy = true),
    BEFORE_DINNER("晚餐前", TargetType.FASTING, isLegacy = true);

    companion object {
        val presets = entries.filterNot { it.isLegacy }
        val postMealPeriods = presets.filter { it.targetType == TargetType.POST_MEAL }

        fun optionsFor(initial: Period?): List<Period> =
            if (initial != null && initial.isLegacy) presets + initial else presets

        fun fromId(id: String): Period? = entries.firstOrNull { it.name == id }
    }
}

enum class RecordSource {
    MANUAL,
    BLE_DEVICE,
    HEALTH_CONNECT,
}

enum class ReminderType {
    GLUCOSE_TEST,
    MEDICATION,
    INSULIN,
    POST_MEAL_TIMER,
}

enum class GlucoseUnit(val symbol: String) {
    MMOL("mmol/L"),
    MGDL("mg/dL"),
}
