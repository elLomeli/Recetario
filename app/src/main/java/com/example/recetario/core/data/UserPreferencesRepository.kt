package com.example.recetario.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.data.model.RecipeFilter
import com.example.recetario.core.data.model.RecipeSort
import com.example.recetario.core.data.model.SourceType
import com.example.recetario.core.image.domain.PendingImageRequest
import com.example.recetario.core.quota.domain.DailyUsage
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

enum class BackupProblem(val key: String) {
    StorageFull("drive_lleno"),
    NeedsConsent("sin_permiso"),
    Failed("fallo");

    companion object {
        fun fromKey(key: String?): BackupProblem? = entries.firstOrNull { it.key == key }
    }
}

data class BackupStatus(
    val account: String? = null,
    val lastBackupAt: Instant? = null,
    val problem: BackupProblem? = null,
    val neededBytes: Long? = null,
)

data class UserPreferences(
    val sort: RecipeSort = RecipeSort.Recent,
    val lastFilter: RecipeFilter = RecipeFilter(),
    val backup: BackupStatus = BackupStatus(),
    val dailyUsage: DailyUsage = DailyUsage(),
    val privacyNoticeAccepted: Boolean = false,
    val dynamicColor: Boolean = false,
    val pendingImageRequest: PendingImageRequest? = null,
)

@Singleton
class UserPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {

    val preferences: Flow<UserPreferences> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { it.toUserPreferences() }
        .distinctUntilChanged()

    suspend fun setSort(sort: RecipeSort) {
        dataStore.edit { it[Keys.sort] = sort.key }
    }

    suspend fun updateLastFilter(transform: (RecipeFilter) -> RecipeFilter) {
        dataStore.edit { prefs ->
            val filter = transform(prefs.lastFilter())
            filter.category?.let { prefs[Keys.filterCategory] = it.key } ?: prefs.remove(Keys.filterCategory)
            filter.sourceType?.let { prefs[Keys.filterSourceType] = it.key } ?: prefs.remove(Keys.filterSourceType)
            prefs[Keys.filterFavorites] = filter.favoritesOnly
        }
    }

    suspend fun setLastBackupAt(at: Instant) {
        dataStore.edit {
            it[Keys.lastBackupAt] = at.toEpochMilli()
            it.remove(Keys.backupProblem)
            it.remove(Keys.backupNeededBytes)
        }
    }

    suspend fun setDriveAccount(email: String?) {
        dataStore.edit { prefs ->
            if (email == null) prefs.remove(Keys.driveAccount) else prefs[Keys.driveAccount] = email
            prefs.remove(Keys.backupProblem)
        }
    }

    suspend fun setBackupProblem(problem: BackupProblem, neededBytes: Long? = null) {
        dataStore.edit { prefs ->
            prefs[Keys.backupProblem] = problem.key
            if (neededBytes == null) prefs.remove(Keys.backupNeededBytes) else prefs[Keys.backupNeededBytes] = neededBytes
        }
    }

    suspend fun recordRead(quotaDay: LocalDate) {
        dataStore.edit { prefs ->
            val usage = prefs.dailyUsage().recordRead(quotaDay)
            prefs[Keys.usageDay] = quotaDay.toString()
            prefs[Keys.usageReads] = usage.reads
        }
    }

    suspend fun setPrivacyNoticeAccepted(accepted: Boolean) {
        dataStore.edit { it[Keys.privacyNoticeAccepted] = accepted }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[Keys.dynamicColor] = enabled }
    }

    suspend fun setPendingImageRequest(request: PendingImageRequest?) {
        dataStore.edit { prefs ->
            if (request == null) {
                prefs.remove(Keys.pendingImageRecipeId)
                prefs.remove(Keys.pendingImageRequestedAt)
            } else {
                prefs[Keys.pendingImageRecipeId] = request.recipeId
                prefs[Keys.pendingImageRequestedAt] = request.requestedAt.toEpochMilli()
            }
        }
    }

    private fun Preferences.toUserPreferences(): UserPreferences = UserPreferences(
        sort = RecipeSort.fromKey(this[Keys.sort]),
        lastFilter = lastFilter(),
        backup = BackupStatus(
            account = this[Keys.driveAccount],
            lastBackupAt = this[Keys.lastBackupAt]?.let(Instant::ofEpochMilli),
            problem = BackupProblem.fromKey(this[Keys.backupProblem]),
            neededBytes = this[Keys.backupNeededBytes],
        ),
        dailyUsage = dailyUsage(),
        privacyNoticeAccepted = this[Keys.privacyNoticeAccepted] ?: false,
        dynamicColor = this[Keys.dynamicColor] ?: false,
        pendingImageRequest = this[Keys.pendingImageRecipeId]?.let { recipeId ->
            this[Keys.pendingImageRequestedAt]?.let { PendingImageRequest(recipeId, Instant.ofEpochMilli(it)) }
        },
    )

    private fun Preferences.lastFilter(): RecipeFilter = RecipeFilter(
        category = this[Keys.filterCategory]?.let(RecipeCategory::fromKey),
        sourceType = this[Keys.filterSourceType]?.let(SourceType::fromKey),
        favoritesOnly = this[Keys.filterFavorites] ?: false,
    )

    private fun Preferences.dailyUsage(): DailyUsage = DailyUsage(
        day = this[Keys.usageDay]?.let(LocalDate::parse),
        reads = this[Keys.usageReads] ?: 0,
    )

    private object Keys {
        val sort = stringPreferencesKey("list_sort")
        val filterCategory = stringPreferencesKey("filter_category")
        val filterSourceType = stringPreferencesKey("filter_source_type")
        val filterFavorites = booleanPreferencesKey("filter_favorites")
        val lastBackupAt = longPreferencesKey("last_backup_at")
        val driveAccount = stringPreferencesKey("drive_account")
        val backupProblem = stringPreferencesKey("backup_problem")
        val backupNeededBytes = longPreferencesKey("backup_needed_bytes")
        val usageDay = stringPreferencesKey("usage_quota_day")
        val usageReads = intPreferencesKey("usage_reads")
        val privacyNoticeAccepted = booleanPreferencesKey("privacy_notice_accepted")
        val dynamicColor = booleanPreferencesKey("dynamic_color")
        val pendingImageRecipeId = longPreferencesKey("pending_image_recipe_id")
        val pendingImageRequestedAt = longPreferencesKey("pending_image_requested_at")
    }
}
