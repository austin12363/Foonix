package org.foonix.core.database

import androidx.room.TypeConverter
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class DatabaseConverters {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @TypeConverter
    fun fromStringList(value: List<String>): String = json.encodeToString(value)

    @TypeConverter
    fun toStringList(value: String): List<String> =
        if (value.isBlank()) emptyList()
        else runCatching { json.decodeFromString<List<String>>(value) }.getOrDefault(emptyList())

    @TypeConverter
    fun fromFloatList(value: List<Float>): String = json.encodeToString(value)

    @TypeConverter
    fun toFloatList(value: String): List<Float> =
        if (value.isBlank()) emptyList()
        else runCatching { json.decodeFromString<List<Float>>(value) }.getOrDefault(emptyList())

    @TypeConverter
    fun fromTagMap(value: Map<String, List<String>>): String = json.encodeToString(value)

    @TypeConverter
    fun toTagMap(value: String): Map<String, List<String>> =
        if (value.isBlank()) emptyMap()
        else runCatching { json.decodeFromString<Map<String, List<String>>>(value) }.getOrDefault(emptyMap())
}
