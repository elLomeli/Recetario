package com.example.recetario.core.database

import androidx.room.TypeConverter
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.data.model.ScanJobState
import com.example.recetario.core.data.model.SourceType
import java.time.Instant

class Converters {

    @TypeConverter
    fun categoryToKey(value: RecipeCategory?): String? = value?.key

    @TypeConverter
    fun keyToCategory(value: String?): RecipeCategory? = value?.let(RecipeCategory::fromKey)

    @TypeConverter
    fun sourceTypeToKey(value: SourceType?): String? = value?.key

    @TypeConverter
    fun keyToSourceType(value: String?): SourceType? = value?.let(SourceType::fromKey)

    @TypeConverter
    fun scanJobStateToKey(value: ScanJobState?): String? = value?.key

    @TypeConverter
    fun keyToScanJobState(value: String?): ScanJobState? = value?.let(ScanJobState::fromKey)

    @TypeConverter
    fun instantToMillis(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun millisToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)
}
