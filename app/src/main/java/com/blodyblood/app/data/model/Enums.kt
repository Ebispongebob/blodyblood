package com.blodyblood.app.data.model

enum class TargetType {
    FASTING,
    POST_MEAL,
}

enum class Period(
    val timeLabel: String,
    val targetType: TargetType,
) {
    FASTING("空腹", TargetType.FASTING),
    AFTER_BREAKFAST("早餐后", TargetType.POST_MEAL),
    BEFORE_LUNCH("午餐前", TargetType.FASTING),
    AFTER_LUNCH("午餐后", TargetType.POST_MEAL),
    BEFORE_DINNER("晚餐前", TargetType.FASTING),
    AFTER_DINNER("晚餐后", TargetType.POST_MEAL),
    BEDTIME("睡前", TargetType.FASTING),
    DAWN("凌晨", TargetType.FASTING),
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
