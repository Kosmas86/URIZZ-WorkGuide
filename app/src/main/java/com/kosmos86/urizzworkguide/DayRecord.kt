package com.kosmos86.urizzworkguide

data class DayRecord(
    val id: Long,
    val date: String,
    val status: String,
    val note: String,
    val totalHours: Double,
    val earnings: Double
)
