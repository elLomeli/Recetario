package com.example.recetario.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.data.model.RecipeFilter
import com.example.recetario.core.data.model.RecipeSort
import com.example.recetario.core.data.model.SourceType
import com.example.recetario.core.image.domain.PendingImageRequest
import com.example.recetario.core.quota.domain.DailyUsage
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UserPreferencesRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.repository() = UserPreferencesRepository(
        PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(folder.root, "test.preferences_pb") },
        ),
    )

    @Test
    fun defaultsWhenNothingWasSaved() = runTest {
        assertEquals(UserPreferences(), repository().preferences.first())
    }

    @Test
    fun savedPreferencesRoundTrip() = runTest {
        val repository = repository()
        val filter = RecipeFilter(category = RecipeCategory.Dessert, sourceType = SourceType.Digitized, favoritesOnly = true)
        val backupAt = Instant.parse("2026-10-12T09:30:00Z")

        repository.setSort(RecipeSort.TotalTime)
        repository.updateLastFilter { filter }
        repository.setLastBackupAt(backupAt)
        repository.setPrivacyNoticeAccepted(true)
        repository.setDynamicColor(true)

        assertEquals(
            UserPreferences(
                sort = RecipeSort.TotalTime,
                lastFilter = filter,
                backup = BackupStatus(lastBackupAt = backupAt),
                privacyNoticeAccepted = true,
                dynamicColor = true,
            ),
            repository.preferences.first(),
        )

        repository.updateLastFilter { it.copy(category = null) }
        assertEquals(filter.copy(category = null), repository.preferences.first().lastFilter)
    }

    @Test
    fun readsAreCountedPerQuotaDay() = runTest {
        val repository = repository()
        val day = LocalDate.of(2026, 10, 12)

        repository.recordRead(day)
        repository.recordRead(day)
        assertEquals(DailyUsage(day, 2), repository.preferences.first().dailyUsage)

        repository.recordRead(day.plusDays(1))
        assertEquals(DailyUsage(day.plusDays(1), 1), repository.preferences.first().dailyUsage)
    }

    @Test
    fun pendingImageRequestCanBeSavedAndCleared() = runTest {
        val repository = repository()
        val request = PendingImageRequest(recipeId = 42, requestedAt = Instant.parse("2026-10-12T18:00:00Z"))

        repository.setPendingImageRequest(request)
        assertEquals(request, repository.preferences.first().pendingImageRequest)

        repository.setPendingImageRequest(null)
        assertNull(repository.preferences.first().pendingImageRequest)
    }

    @Test
    fun aSuccessfulBackupClearsTheLastProblem() = runTest {
        val repository = repository()
        repository.setDriveAccount("cocina@example.com")
        repository.setBackupProblem(BackupProblem.StorageFull, neededBytes = 5_000)
        assertEquals(
            BackupStatus(account = "cocina@example.com", problem = BackupProblem.StorageFull, neededBytes = 5_000),
            repository.preferences.first().backup,
        )

        repository.setLastBackupAt(Instant.ofEpochSecond(10))

        assertEquals(
            BackupStatus(account = "cocina@example.com", lastBackupAt = Instant.ofEpochSecond(10)),
            repository.preferences.first().backup,
        )
    }
}
