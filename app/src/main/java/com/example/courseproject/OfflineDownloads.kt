package com.example.courseproject

import android.app.Notification
import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Scheduler
import com.google.gson.Gson
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

@UnstableApi
internal class AuthenticatedMediaDataSource(private val context: Context) : DataSource {
    private val source = DefaultHttpDataSource.Factory().createDataSource()

    override fun addTransferListener(listener: TransferListener) = source.addTransferListener(listener)

    override fun open(dataSpec: DataSpec): Long {
        val url = dataSpec.uri.toString().toHttpUrlOrNull() ?: throw IOException("Некорректный адрес видео")
        val ownerId = dataSpec.key?.substringBefore(":")
        val cookie = Accounts.get(context).mediaCookie(url, ownerId)
        if (cookie == null) source.clearRequestProperty("Cookie")
        else source.setRequestProperty("Cookie", cookie)
        return source.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = source.read(buffer, offset, length)
    override fun getUri(): Uri? = source.uri
    override fun getResponseHeaders(): Map<String, List<String>> = source.responseHeaders
    override fun close() = source.close()
}

@UnstableApi
internal object OfflineDownloads {
    private const val CHANNEL = "film_downloads"
    private val executor = Executors.newFixedThreadPool(2)
    private var downloadManager: DownloadManager? = null
    private var downloadCache: SimpleCache? = null
    private val gson = Gson()

    @Synchronized
    fun cache(context: Context): SimpleCache {
        return downloadCache ?: SimpleCache(
            File(context.applicationContext.filesDir, "film_downloads"),
            NoOpCacheEvictor(),
            StandaloneDatabaseProvider(context.applicationContext)
        ).also { downloadCache = it }
    }

    fun networkFactory(context: Context): DataSource.Factory =
        DefaultDataSource.Factory(context.applicationContext, DataSource.Factory {
            AuthenticatedMediaDataSource(context.applicationContext)
        })

    @Synchronized
    fun manager(context: Context): DownloadManager {
        return downloadManager ?: DownloadManager(
            context.applicationContext,
            StandaloneDatabaseProvider(context.applicationContext),
            cache(context),
            networkFactory(context),
            executor
        ).also {
            it.maxParallelDownloads = 2
            it.resumeDownloads()
            downloadManager = it
        }
    }

    fun ownerPrefix(ownerId: String): String {
        val server = BuildConfig.BOCHKINO_API_BASE_URL.trim().trimEnd('/')
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(server.toByteArray(Charsets.UTF_8))
        val serverId = digest.take(12).joinToString("") { "%02x".format(it.toInt() and 0xff) }
        return "$ownerId:$serverId:"
    }

    fun start(context: Context, film: Film, ownerId: String) {
        require(film.videoUrl.startsWith("http")) { "Для этого видео загрузка недоступна" }
        val id = "${ownerPrefix(ownerId)}${film.downloadKey}"
        val request = DownloadRequest.Builder(id, Uri.parse(film.videoUrl))
            .setCustomCacheKey(id)
            .setData(gson.toJson(film).toByteArray(Charsets.UTF_8))
            .build()
        DownloadService.sendAddDownload(context, FilmDownloadService::class.java, request, true)
    }

    fun remove(context: Context, download: Download) {
        DownloadService.sendRemoveDownload(context, FilmDownloadService::class.java, download.request.id, false)
    }

    fun film(download: Download): Film? =
        runCatching { gson.fromJson(download.request.data.toString(Charsets.UTF_8), Film::class.java) }.getOrNull()

    fun offlineFactory(context: Context): DataSource.Factory = CacheDataSource.Factory()
        .setCache(cache(context))
        .setCacheWriteDataSinkFactory(null)

    fun notificationHelper(context: Context) = DownloadNotificationHelper(context, CHANNEL)
}

@UnstableApi
class FilmDownloadService : DownloadService(
    1001, DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL, "film_downloads",
    com.example.courseproject.R.string.app_name, 0
) {
    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf(startId)
    }

    override fun getDownloadManager(): DownloadManager = OfflineDownloads.manager(this)
    override fun getScheduler(): Scheduler? = null
    override fun getForegroundNotification(downloads: List<Download>, notMetRequirements: Int): Notification =
        OfflineDownloads.notificationHelper(this).buildProgressNotification(
            this, android.R.drawable.stat_sys_download, null, null, downloads, notMetRequirements
        )
}
