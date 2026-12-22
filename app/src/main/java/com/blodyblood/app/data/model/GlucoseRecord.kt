package com.blodyblood.app.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "glucose_records",
    indices = [
        Index(value = ["measured_at"]),
        Index(value = ["member_id", "measured_at"]),
    ],
)
data class GlucoseRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "member_id", defaultValue = "1")
    val memberId: Long = 1L,
    @ColumnInfo(name = "value_mmol")
    val valueMmol: Double,
    @ColumnInfo(name = "period")
    val period: Period,
    @ColumnInfo(name = "measured_at")
    val measuredAt: Long,
    @ColumnInfo(name = "tags_json")
    val tagsJson: String = "[]",
    @ColumnInfo(name = "note")
    val note: String = "",
    @ColumnInfo(name = "source")
    val source: RecordSource = RecordSource.MANUAL,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "meal_tag")
    val mealTag: MealTag? = null,
)
