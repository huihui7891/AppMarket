package com.app.market.data.repository

import com.app.market.data.remote.coolapk.CoolapkApi
import com.app.market.domain.exception.MarketException
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.model.market.MarketAppInfo
import com.app.market.domain.repository.InstalledPackagesRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngineBase
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.callContext
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpProtocolVersion
import io.ktor.http.HttpStatusCode
import io.ktor.util.date.GMTDate
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.InternalAPI
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CoolapkDownloadTest {
    @Test
    fun batchUpdatesDownloadWithoutRequiringDetailsAndSerializeResolution() = runBlocking {
        val engine = CoolapkDownloadEngine()
        val client = HttpClient(engine)
        try {
            val repository = CoolapkRepositoryImpl(CoolapkApi(client, Json), InstalledPackagesRepository { emptyList() })
            val apps = (1..4).map { app(it) }

            val results = apps.map { app -> async { repository.downloadUpdateMeta(app) } }.awaitAll()

            assertEquals(List(4) { "/v6/apk/download" }, engine.paths)
            assertEquals(1, engine.maxActive.get())
            results.zip(apps).forEach { (meta, app) ->
                assertEquals(app.appId, meta.appId)
                assertEquals(app.packageName, meta.packageName)
                assertEquals(app.versionCode, meta.versionCode)
                assertEquals(app.installedBaseApkPath, meta.installedBaseApkPath)
                assertEquals("https://cdn.example/app.apk", meta.url)
            }
        } finally {
            client.close()
        }
    }

    @Test
    fun missingUpdateIdentifiersAreResolvedFromDetails() = runBlocking {
        val engine = CoolapkDownloadEngine(provideDetails = true)
        val client = HttpClient(engine)
        try {
            val repository = CoolapkRepositoryImpl(CoolapkApi(client, Json), InstalledPackagesRepository { emptyList() })
            val meta = repository.downloadUpdateMeta(app(1).copy(appId = 0L, versionCode = 0L))

            assertEquals(listOf("/v6/apk/detail", "/v6/apk/download"), engine.paths)
            assertEquals(42L, meta.appId)
            assertEquals(20L, meta.versionCode)
            assertEquals("/installed/base.apk", meta.installedBaseApkPath)
            assertEquals(listOf("42" to "20"), engine.downloadVersions)
        } finally {
            client.close()
        }
    }

    @Test
    fun nullDataKeepsTheSourceErrorMessage() = runBlocking {
        val engine = CoolapkDownloadEngine()
        val client = HttpClient(engine)
        try {
            val error = assertFailsWith<MarketException> { CoolapkApi(client, Json).detail("com.example.app1") }
            assertContains(error.message.orEmpty(), "请稍后再试")
        } finally {
            client.close()
        }
    }

    private fun app(index: Int) = MarketAppInfo(
        appId = index.toLong(),
        packageName = "com.example.app$index",
        displayName = "App $index",
        publisherName = "",
        versionName = "2.0",
        versionCode = 20L,
        icon = "",
        apkSize = 1024L,
        ratingScore = 0.0,
        installedBaseApkPath = "/installed/base.apk",
        source = AppSource.COOLAPK,
    )
}

/** 详情可为空、下载端点仍可用，复现批量更新不应依赖详情接口的场景。 */
@OptIn(InternalAPI::class)
private class CoolapkDownloadEngine(private val provideDetails: Boolean = false) : HttpClientEngineBase("coolapk-download-test") {
    override val config = HttpClientEngineConfig()
    val paths = CopyOnWriteArrayList<String>()
    val downloadVersions = CopyOnWriteArrayList<Pair<String?, String?>>()
    private val active = AtomicInteger()
    val maxActive = AtomicInteger()

    override suspend fun execute(data: HttpRequestData): HttpResponseData {
        val context = callContext()
        val current = active.incrementAndGet()
        maxActive.updateAndGet { maxOf(it, current) }
        try {
            paths += data.url.encodedPath
            delay(10L)
            val download = data.url.encodedPath == "/v6/apk/download"
            if (download) downloadVersions += data.url.parameters["aid"] to data.url.parameters["vc"]
            val body = when {
                download -> ""
                provideDetails -> """{"data":{"id":42,"apkname":"com.example.app1","title":"App","apkversioncode":20,"apkversionname":"2.0","apklength":1024}}"""
                else -> """{"status":-1,"data":null,"message":"请稍后再试"}"""
            }
            return HttpResponseData(
                statusCode = if (download) HttpStatusCode.Found else HttpStatusCode.OK,
                requestTime = GMTDate(),
                headers = Headers.build {
                    append(HttpHeaders.ContentType, "application/json")
                    if (download) append(HttpHeaders.Location, "https://dl.coolapk.com/?extra=https%3A%2F%2Fcdn.example%2Fapp.apk")
                },
                version = HttpProtocolVersion.HTTP_1_1,
                body = ByteReadChannel(body.encodeToByteArray()),
                callContext = context,
            )
        } finally {
            active.decrementAndGet()
        }
    }
}
