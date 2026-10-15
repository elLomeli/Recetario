package com.example.recetario.testing

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.hilt.work.HiltWorkerFactory
import androidx.room.Room
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.recetario.core.ai.AiFailure
import com.example.recetario.core.ai.AiModule
import com.example.recetario.core.ai.RecipeTranscriber
import com.example.recetario.core.backup.BackupClient
import com.example.recetario.core.backup.BackupModule
import com.example.recetario.core.backup.BackupTempDir
import com.example.recetario.core.backup.RemoteFolder
import com.example.recetario.core.backup.RemoteSnapshot
import com.example.recetario.core.backup.domain.RemoteFile
import com.example.recetario.core.data.ApplicationScope
import com.example.recetario.core.data.CoreModule
import com.example.recetario.core.data.DataModule
import com.example.recetario.core.data.DefaultDispatcher
import com.example.recetario.core.data.IoDispatcher
import com.example.recetario.core.data.RecipeFileStore
import com.example.recetario.core.data.RecipeRepository
import com.example.recetario.core.data.RoomRecipeRepository
import com.example.recetario.core.data.RoomScanRepository
import com.example.recetario.core.data.ScanRepository
import com.example.recetario.core.database.DatabaseModule
import com.example.recetario.core.database.CreateDefaultCookbook
import com.example.recetario.core.database.RecetarioDatabase
import com.example.recetario.core.database.RecipeDao
import com.example.recetario.core.database.ScanDao
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class TestRoot(val dir: File)

class TestClock(var now: Instant, private val zone: ZoneId = ZoneId.systemDefault()) : Clock() {
    override fun getZone(): ZoneId = zone

    override fun withZone(zone: ZoneId): Clock = TestClock(now, zone)

    override fun instant(): Instant = now
}

@Singleton
class FakeTranscriber @Inject constructor() : RecipeTranscriber {
    var answer: () -> String = { throw AiFailure.Temporary() }
    var calls = 0

    override suspend fun transcribe(jpegPages: List<ByteArray>): String {
        calls++
        return answer()
    }
}

@Singleton
class FakeDriveClient @Inject constructor() : BackupClient {
    data class Stored(val id: String, val folder: RemoteFolder, val name: String, val sha256: String, val bytes: ByteArray)

    val files = linkedMapOf<String, Stored>()
    private var nextId = 1

    override suspend fun accountEmail(): String = "cocina@example.com"

    override suspend fun freeBytes(): Long? = null

    override suspend fun snapshot(): RemoteSnapshot {
        fun inFolder(folder: RemoteFolder) = files.values.filter { it.folder == folder }
            .map { RemoteFile(it.id, it.name, it.sha256, it.bytes.size.toLong()) }
        return RemoteSnapshot(inFolder(RemoteFolder.Root), inFolder(RemoteFolder.Images), inFolder(RemoteFolder.Scans))
    }

    override suspend fun upload(folder: RemoteFolder, name: String, source: File, sha256: String, existingId: String?) {
        val id = existingId ?: "remote-${nextId++}"
        files[id] = Stored(id, folder, name, sha256, source.readBytes())
    }

    override suspend fun download(id: String, target: File) {
        target.writeBytes(files.getValue(id).bytes)
    }

    override suspend fun delete(id: String) {
        files.remove(id)
    }
}

@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [CoreModule::class])
object TestCoreModule {

    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @DefaultDispatcher
    fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

    @Provides
    @Singleton
    fun provideTestClock(): TestClock = TestClock(Instant.now())

    @Provides
    fun provideClock(clock: TestClock): Clock = clock

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}

@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [DatabaseModule::class])
object TestDatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): RecetarioDatabase =
        Room.inMemoryDatabaseBuilder(context, RecetarioDatabase::class.java).addCallback(CreateDefaultCookbook).build()

    @Provides
    fun provideRecipeDao(database: RecetarioDatabase): RecipeDao = database.recipeDao()

    @Provides
    fun provideScanDao(database: RecetarioDatabase): ScanDao = database.scanDao()
}

@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [DataModule::class])
abstract class TestDataModule {

    @Binds
    abstract fun bindRecipeRepository(impl: RoomRecipeRepository): RecipeRepository

    @Binds
    abstract fun bindScanRepository(impl: RoomScanRepository): ScanRepository

    companion object {

        @Provides
        @Singleton
        fun provideTestRoot(@ApplicationContext context: Context): TestRoot =
            TestRoot(File(context.cacheDir, "flow-test-${UUID.randomUUID()}").apply { mkdirs() })

        @Provides
        @Singleton
        fun provideRecipeFileStore(root: TestRoot, @IoDispatcher io: CoroutineDispatcher, clock: Clock): RecipeFileStore =
            RecipeFileStore(File(root.dir, "files"), io, clock)

        @Provides
        @Singleton
        fun providePreferences(root: TestRoot): DataStore<Preferences> =
            PreferenceDataStoreFactory.create(produceFile = { File(root.dir, "test.preferences_pb") })

        @Provides
        @Singleton
        fun provideWorkManager(@ApplicationContext context: Context, workerFactory: HiltWorkerFactory): WorkManager {
            WorkManagerTestInitHelper.initializeTestWorkManager(
                context,
                Configuration.Builder().setExecutor(SynchronousExecutor()).setWorkerFactory(workerFactory).build(),
            )
            return WorkManager.getInstance(context)
        }
    }
}

@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [AiModule::class])
abstract class TestAiModule {

    @Binds
    abstract fun bindTranscriber(impl: FakeTranscriber): RecipeTranscriber
}

@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [BackupModule::class])
abstract class TestBackupModule {

    @Binds
    abstract fun bindBackupClient(impl: FakeDriveClient): BackupClient

    companion object {

        @Provides
        @BackupTempDir
        fun provideBackupTempDir(root: TestRoot): File = File(root.dir, "backup")
    }
}
