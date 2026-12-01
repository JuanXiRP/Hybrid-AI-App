package com.example.hybrid_ai_app.core.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.hybrid_ai_app.core.data.remote.dto.WeekDto

@Entity(tableName = "workout_plans")
data class WorkoutPlanEntity(
    @PrimaryKey
    val id: String = "active_plan",
    val durationWeeks: Int,
    val goal: String,
    val weeks: List<WeekDto>,
    /** When this plan became the active one; logs older than this belong to a previous plan. */
    val createdAt: Long = 0,
)
