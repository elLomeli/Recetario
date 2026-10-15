package com.example.recetario.core.backup

import com.example.recetario.core.backup.domain.RemoteFile
import com.example.recetario.core.data.IoDispatcher
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import okio.source

@Serializable
private data class DriveFile(
    val id: String,
    val name: String = "",
    val size: Long? = null,
    val appProperties: Map<String, String> = emptyMap(),
)

@Serializable
private data class DriveFileList(val files: List<DriveFile> = emptyList(), val nextPageToken: String? = null)

@Serializable
private data class DriveAbout(val user: DriveUser? = null, val storageQuota: DriveQuota? = null)

@Serializable
private data class DriveUser(val emailAddress: String? = null)

@Serializable
private data class DriveQuota(val limit: Long? = null, val usage: Long? = null)

@Serializable
private data class DriveErrorBody(val error: DriveError? = null)

@Serializable
private data class DriveError(val errors: List<DriveErrorReason> = emptyList())

@Serializable
private data class DriveErrorReason(val reason: String? = null)

@Serializable
private data class FileMetadata(
    val name: String? = null,
    val mimeType: String? = null,
    val parents: List<String>? = null,
    @SerialName("appProperties") val appProperties: Map<String, String>? = null,
)

private data class Folders(val root: String, val images: String, val scans: String)

@Singleton
class DriveBackupClient @Inject constructor(
    private val http: OkHttpClient,
    private val authorizer: DriveAuthorizer,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : BackupClient {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }
    private val folderLock = Mutex()
    private var folders: Folders? = null

    override suspend fun accountEmail(): String =
        about().user?.emailAddress ?: throw BackupException.Unavailable()

    override suspend fun freeBytes(): Long? {
        val quota = about().storageQuota ?: return null
        val limit = quota.limit ?: return null
        return (limit - (quota.usage ?: 0)).coerceAtLeast(0)
    }

    override suspend fun snapshot(): RemoteSnapshot {
        val ids = folders()
        return RemoteSnapshot(
            exports = list(ids.root).filter { it.name.endsWith(JSON_EXTENSION) },
            images = list(ids.images),
            scans = list(ids.scans),
        )
    }

    override suspend fun upload(folder: RemoteFolder, name: String, source: File, sha256: String, existingId: String?) {
        val ids = folders()
        val parent = when (folder) {
            RemoteFolder.Root -> ids.root
            RemoteFolder.Images -> ids.images
            RemoteFolder.Scans -> ids.scans
        }
        val metadata = FileMetadata(
            name = name,
            parents = if (existingId == null) listOf(parent) else null,
            appProperties = mapOf(SHA_PROPERTY to sha256),
        )
        val sessionUrl = send({ token ->
            val url = UPLOAD_URL.newBuilder()
                .apply { if (existingId != null) addPathSegment(existingId) }
                .addQueryParameter("uploadType", "resumable")
                .build()
            val body = json.encodeToString(FileMetadata.serializer(), metadata).toRequestBody(JSON_TYPE)
            Request.Builder()
                .url(url)
                .header(AUTHORIZATION, "$BEARER$token")
                .header("X-Upload-Content-Length", source.length().toString())
                .method(if (existingId == null) "POST" else "PATCH", body)
                .build()
        }) { response -> response.header("Location") ?: throw BackupException.Unavailable() }
        sendContent(sessionUrl.toHttpUrl(), source)
    }

    override suspend fun download(id: String, target: File) {
        send({ token ->
            Request.Builder()
                .url(FILES_URL.newBuilder().addPathSegment(id).addQueryParameter("alt", "media").build())
                .header(AUTHORIZATION, "$BEARER$token")
                .build()
        }) { response ->
            val body = response.body
            target.outputStream().use { output -> body.byteStream().use { it.copyTo(output) } }
        }
    }

    override suspend fun delete(id: String) {
        send({ token ->
            Request.Builder()
                .url(FILES_URL.newBuilder().addPathSegment(id).build())
                .header(AUTHORIZATION, "$BEARER$token")
                .delete()
                .build()
        }) { }
    }

    private suspend fun about(): DriveAbout = send({ token ->
        Request.Builder()
            .url(ABOUT_URL.newBuilder().addQueryParameter("fields", "user(emailAddress),storageQuota(limit,usage)").build())
            .header(AUTHORIZATION, "$BEARER$token")
            .build()
    }) { decode(DriveAbout.serializer(), it) }

    private suspend fun folders(): Folders = folderLock.withLock {
        folders ?: run {
            val root = folder(ROOT_FOLDER, "root")
            Folders(root, folder(IMAGES_FOLDER, root), folder(SCANS_FOLDER, root)).also { folders = it }
        }
    }

    private suspend fun folder(name: String, parent: String): String {
        val query = "name = '$name' and '$parent' in parents and mimeType = '$FOLDER_TYPE' and trashed = false"
        val existing = send({ token ->
            Request.Builder()
                .url(FILES_URL.newBuilder().addQueryParameter("q", query).addQueryParameter("fields", "files(id)").build())
                .header(AUTHORIZATION, "$BEARER$token")
                .build()
        }) { decode(DriveFileList.serializer(), it) }.files.firstOrNull()
        if (existing != null) return existing.id
        val metadata = FileMetadata(name = name, mimeType = FOLDER_TYPE, parents = listOf(parent))
        return send({ token ->
            Request.Builder()
                .url(FILES_URL.newBuilder().addQueryParameter("fields", "id").build())
                .header(AUTHORIZATION, "$BEARER$token")
                .post(json.encodeToString(FileMetadata.serializer(), metadata).toRequestBody(JSON_TYPE))
                .build()
        }) { decode(DriveFile.serializer(), it) }.id
    }

    private suspend fun list(folderId: String): List<RemoteFile> {
        val files = mutableListOf<RemoteFile>()
        var pageToken: String? = null
        do {
            val page = send({ token ->
                val url = FILES_URL.newBuilder()
                    .addQueryParameter("q", "'$folderId' in parents and trashed = false and mimeType != '$FOLDER_TYPE'")
                    .addQueryParameter("fields", "nextPageToken,files(id,name,size,appProperties)")
                    .addQueryParameter("pageSize", PAGE_SIZE.toString())
                    .apply { pageToken?.let { addQueryParameter("pageToken", it) } }
                    .build()
                Request.Builder().url(url).header(AUTHORIZATION, "$BEARER$token").build()
            }) { decode(DriveFileList.serializer(), it) }
            page.files.mapTo(files) { RemoteFile(it.id, it.name, it.appProperties[SHA_PROPERTY], it.size) }
            pageToken = page.nextPageToken
        } while (pageToken != null)
        return files
    }

    private suspend fun sendContent(session: HttpUrl, source: File) {
        val total = source.length()
        var offset = 0L
        repeat(MAX_ATTEMPTS) { attempt ->
            val done = try {
                send({ _ ->
                    Request.Builder()
                        .url(session)
                        .header("Content-Range", if (total == 0L) "bytes */0" else "bytes $offset-${total - 1}/$total")
                        .put(FileSlice(source, offset, BINARY_TYPE))
                        .build()
                }) { true }
            } catch (e: IOException) {
                if (e is BackupException.StorageFull || e is BackupException.NeedsConsent) throw e
                delay(backoff(attempt))
                offset = uploadedBytes(session, total) ?: return
                false
            }
            if (done) return
        }
        throw BackupException.Unavailable()
    }

    private suspend fun uploadedBytes(session: HttpUrl, total: Long): Long? = withContext(ioDispatcher) {
        val request = Request.Builder()
            .url(session)
            .header("Content-Range", "bytes */$total")
            .put(ByteArray(0).toRequestBody())
            .build()
        http.newCall(request).execute().use { response ->
            when {
                response.isSuccessful -> null
                response.code == RESUME_INCOMPLETE ->
                    response.header("Range")?.substringAfterLast('-')?.toLongOrNull()?.plus(1) ?: 0L
                else -> throw BackupException.Unavailable()
            }
        }
    }

    private suspend fun <T> send(build: (String) -> Request, parse: (Response) -> T): T {
        repeat(MAX_ATTEMPTS) { attempt ->
            val token = authorizer.accessToken()
            val outcome = withContext(ioDispatcher) {
                http.newCall(build(token)).execute().use { response ->
                    if (response.isSuccessful) {
                        Result.success(parse(response))
                    } else {
                        Result.failure(failureFor(response))
                    }
                }
            }
            outcome.onSuccess { return it }
            when (val failure = outcome.exceptionOrNull()) {
                is ExpiredToken -> authorizer.invalidate(token)
                is Retryable -> delay(backoff(attempt))
                else -> throw requireNotNull(failure)
            }
        }
        throw BackupException.Unavailable()
    }

    private fun failureFor(response: Response): Exception {
        val reasons = try {
            json.decodeFromString(DriveErrorBody.serializer(), response.body.string()).error?.errors.orEmpty()
                .mapNotNull { it.reason }
        } catch (e: SerializationException) {
            emptyList()
        } catch (e: IllegalArgumentException) {
            emptyList()
        }
        return when {
            response.code == UNAUTHORIZED -> ExpiredToken()
            "storageQuotaExceeded" in reasons -> BackupException.StorageFull(null)
            response.code == TOO_MANY_REQUESTS || response.code >= SERVER_ERROR -> Retryable()
            reasons.any { it in rateLimitReasons } -> Retryable()
            response.code == FORBIDDEN -> BackupException.NeedsConsent()
            else -> BackupException.Unavailable()
        }
    }

    private fun <T> decode(serializer: KSerializer<T>, response: Response): T = try {
        json.decodeFromString(serializer, response.body.string())
    } catch (e: SerializationException) {
        throw BackupException.Unavailable(e)
    }

    private fun backoff(attempt: Int) = BASE_BACKOFF * (1 shl attempt)

    private class ExpiredToken : Exception()

    private class Retryable : Exception()

    private class FileSlice(private val file: File, private val offset: Long, private val type: MediaType) : RequestBody() {
        override fun contentType(): MediaType = type

        override fun contentLength(): Long = file.length() - offset

        override fun writeTo(sink: BufferedSink) {
            file.inputStream().use { input ->
                input.skip(offset)
                sink.writeAll(input.source())
            }
        }
    }

    private companion object {
        val FILES_URL = "https://www.googleapis.com/drive/v3/files".toHttpUrl()
        val ABOUT_URL = "https://www.googleapis.com/drive/v3/about".toHttpUrl()
        val UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files".toHttpUrl()
        val JSON_TYPE = "application/json; charset=UTF-8".toMediaType()
        val BINARY_TYPE = "application/octet-stream".toMediaType()
        val BASE_BACKOFF = 2.seconds
        val rateLimitReasons = setOf("rateLimitExceeded", "userRateLimitExceeded")
        const val ROOT_FOLDER = "Recetario"
        const val IMAGES_FOLDER = "imagenes"
        const val SCANS_FOLDER = "escaneos"
        const val FOLDER_TYPE = "application/vnd.google-apps.folder"
        const val SHA_PROPERTY = "sha256"
        const val JSON_EXTENSION = ".json"
        const val AUTHORIZATION = "Authorization"
        const val BEARER = "Bearer "
        const val PAGE_SIZE = 1000
        const val MAX_ATTEMPTS = 5
        const val UNAUTHORIZED = 401
        const val FORBIDDEN = 403
        const val TOO_MANY_REQUESTS = 429
        const val SERVER_ERROR = 500
        const val RESUME_INCOMPLETE = 308
    }
}
