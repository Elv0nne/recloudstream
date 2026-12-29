package com.lagradost.cloudstream3.network

import com.lagradost.cloudstream3.USER_AGENT
import io.ktor.http.Url
import io.ktor.http.decodeURLPart
import okhttp3.Interceptor
import okhttp3.Request

/**
 * When used as Interceptor additionalUrls cannot be returned, use WebViewResolver(...).resolveUsingWebView(...)
 * @param interceptUrl will stop the WebView when reaching this url.
 * @param additionalUrls this will make resolveUsingWebView also return all other requests matching the list of Regex.
 * @param userAgent if null then will use the default user agent
 * @param useOkhttp will try to use the okhttp client as much as possible, but this might cause some requests to fail. Disable for cloudflare.
 * @param script pass custom js to execute
 * @param scriptCallback will be called with the result from custom js
 * @param timeout close webview after timeout
 * */
expect class WebViewResolver(
    interceptUrl: Regex,
    additionalUrls: List<Regex> = emptyList(),
    userAgent: String? = USER_AGENT,
    useOkhttp: Boolean = true,
    script: String? = null,
    scriptCallback: ((String) -> Unit)? = null,
    timeout: Long = DEFAULT_TIMEOUT
) : Interceptor {
    companion object {
        val DEFAULT_TIMEOUT: Long
        var webViewUserAgent: String?
    }

    /**
     * @param requestCallBack asynchronously return matched requests by either interceptUrl or additionalUrls. If true, destroy WebView.
     * @return the final request (by interceptUrl) and all the collected urls (by additionalUrls).
     * */
    suspend fun resolveUsingWebView(
        url: String,
        referer: String? = null,
        method: String = "GET",
        requestCallBack: (Request) -> Boolean = { false },
    ) : Pair<Request?, List<Request>>

    /**
     * @param requestCallBack asynchronously return matched requests by either interceptUrl or additionalUrls. If true, destroy WebView.
     * @return the final request (by interceptUrl) and all the collected urls (by additionalUrls).
     * */
    suspend fun resolveUsingWebView(
        url: String,
        referer: String? = null,
        headers: Map<String, String> = emptyMap(),
        method: String = "GET",
        requestCallBack: (Request) -> Boolean = { false },
    ) : Pair<Request?, List<Request>>

    /**
     * @param requestCallBack asynchronously return matched requests by either interceptUrl or additionalUrls. If true, destroy WebView.
     * @return the final request (by interceptUrl) and all the collected urls (by additionalUrls).
     * */
    suspend fun resolveUsingWebView(
        request: Request,
        requestCallBack: (Request) -> Boolean = { false }
    ): Pair<Request?, List<Request>>
}

internal object WebViewUrlHelper {
    fun isHttpUrl(webViewUrl: String): Boolean =
        webViewUrl.startsWith("http://", ignoreCase = true) ||
            webViewUrl.startsWith("https://", ignoreCase = true)

    fun extractUrlPath(webViewUrl: String): String {
        return runCatching {
            val rawPath = Url(webViewUrl).encodedPath
            runCatching { rawPath.decodeURLPart() }.getOrDefault(rawPath)
        }.getOrElse {
            val afterScheme = webViewUrl.substringAfter("://", missingDelimiterValue = "")
            val authorityAndPath = afterScheme.substringBefore('?').substringBefore('#')
            val pathStart = authorityAndPath.indexOf('/')
            if (pathStart < 0) "" else authorityAndPath.substring(pathStart)
        }
    }

    fun isBlacklistedUrl(webViewUrl: String, blacklistedFiles: List<String>): Boolean {
        if (webViewUrl.startsWith("wss://", ignoreCase = true)) return true
        if (webViewUrl.endsWith("/favicon.ico", ignoreCase = true)) return true
        if (!isHttpUrl(webViewUrl)) return false
        val decodedPath = extractUrlPath(webViewUrl)
        return decodedPath.endsWith("/favicon.ico", ignoreCase = true) ||
            blacklistedFiles.any { decodedPath.contains(it) }
    }
}
