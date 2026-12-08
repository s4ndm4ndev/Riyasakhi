package com.rhythmcoders.riyasakhi.data.db

import androidx.room.TypeConverter
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

class Converters {
    @TypeConverter
    fun dateToEpochDay(date: LocalDate?): Long? = date?.toEpochDay()

    @TypeConverter
    fun epochDayToDate(day: Long?): LocalDate? = day?.let(LocalDate::ofEpochDay)

    @TypeConverter
    fun instantToMillis(instant: Instant?): Long? = instant?.toEpochMilli()

    @TypeConverter
    fun millisToInstant(millis: Long?): Instant? = millis?.let(Instant::ofEpochMilli)

    @TypeConverter
    fun stringListToJson(list: List<String>): String = Json.encodeToString(stringList, list)

    @TypeConverter
    fun jsonToStringList(json: String): List<String> = Json.decodeFromString(stringList, json)

    private companion object {
        val stringList = ListSerializer(String.serializer())
    }
}
