package com.lagradost.cloudstream3

import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.util.concurrent.TimeUnit


class DownloaderTestImpl private constructor(
    private val customBuilder: OkHttpClient.Builder?
) : Downloader() {
    @Volatile
    private var cachedBaseClient: OkHttpClient? = null

    @Volatile
    private var cachedClient: OkHttpClient? = null

    private fun resolveClient(): OkHttpClient {
        customBuilder?.let { builder ->
            return cachedClient ?: synchronized(this) {
                cachedClient ?: builder.readTimeout(30, TimeUnit.SECONDS).build().also {
                    cachedClient = it
                }
            }
        }
        val currentBase = app.baseClient
        val existing = cachedClient
        if (existing != null && cachedBaseClient === currentBase) {
            return existing
        }
        return synchronized(this) {
            val latestBase = app.baseClient
            val lockedExisting = cachedClient
            if (lockedExisting != null && cachedBaseClient === latestBase) {
                lockedExisting
            } else {
                latestBase.newBuilder()
                    .cache(null)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .build()
                    .also {
                        cachedBaseClient = latestBase
                        cachedClient = it
                    }
            }
        }
    }

    override fun execute(request: Request): Response {
        val httpMethod: String = request.httpMethod()
        val url: String = request.url()
        val headers: Map<String, List<String>> = request.headers()
        val dataToSend: ByteArray? = request.dataToSend()
        var requestBody: RequestBody? = null
        if (dataToSend != null) {
            requestBody = dataToSend.toRequestBody(null, 0, dataToSend.size)
        }
        val requestBuilder: okhttp3.Request.Builder = okhttp3.Request.Builder()
            .method(httpMethod, requestBody).url(url)
            .addHeader("User-Agent", USER_AGENT)

        for ((headerName, headerValueList) in headers) {
            if (headerValueList.size > 1) {
                requestBuilder.removeHeader(headerName)
                for (headerValue in headerValueList) {
                    requestBuilder.addHeader(headerName, headerValue)
                }
            } else if (headerValueList.size == 1) {
                requestBuilder.header(headerName, headerValueList[0])
            }
        }
        resolveClient().newCall(requestBuilder.build()).execute().use { response ->
            if (response.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", url)
            }
            val body = response.body
            val responseBodyToReturn: String = body.string()
            val latestUrl = response.request.url.toString()
            return Response(
                response.code, response.message, response.headers.toMultimap(),
                responseBodyToReturn, latestUrl
            )
        }
    }

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/116.0.0.0 Safari/537.36"
        @Volatile
        private var instance: DownloaderTestImpl? = null

        /**
         * It's recommended to call exactly once in the entire lifetime of the application.
         *
         * @param builder if null, lazily derives from [app.baseClient] (inheriting shared pool, DoH, and Conscrypt)
         * @return a new instance of [DownloaderTestImpl]
         */
        fun init(builder: OkHttpClient.Builder?): DownloaderTestImpl? {
            return synchronized(this) {
                DownloaderTestImpl(builder).also { instance = it }
            }
        }

        fun getInstance(): DownloaderTestImpl? {
            return instance ?: synchronized(this) {
                instance ?: init(null)
            }
        }
    }
}