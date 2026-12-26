package com.lagradost.cloudstream3.ui

import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.fragment.app.FragmentActivity
import androidx.navigation.fragment.findNavController
import com.lagradost.cloudstream3.MainActivity
import com.lagradost.cloudstream3.USER_AGENT
import com.lagradost.cloudstream3.databinding.FragmentWebviewBinding
import com.lagradost.cloudstream3.mvvm.safe
import com.lagradost.cloudstream3.network.WebViewResolver
import com.lagradost.cloudstream3.utils.AppContextUtils.loadRepository
import java.lang.ref.WeakReference

class WebviewFragment : BaseFragment<FragmentWebviewBinding>(
    BaseFragment.BindingCreator.Inflate(FragmentWebviewBinding::inflate)
) {
    private var isWebViewDestroyed = false

    override fun fixLayout(view: View) = Unit

    override fun onBindingCreated(binding: FragmentWebviewBinding) {
        isWebViewDestroyed = false
        val url = arguments?.getString(WEBVIEW_URL)
        if (url.isNullOrBlank()) {
            findNavController().popBackStack()
            return
        }

        binding.webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val requestUrl = request?.url.toString()
                val performedAction = MainActivity.handleAppIntentUrl(activity, requestUrl, true)
                if (performedAction) {
                    findNavController().popBackStack()
                    return true
                }

                return super.shouldOverrideUrlLoading(view, request)
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    detail?.didCrash() == true
                } else {
                    false
                }
                Log.w(TAG, "WebView renderer process gone (didCrash=$didCrash)")
                val navController = if (isAdded) safe { findNavController() } else null
                cleanupWebView(view ?: binding.webView)
                navController?.popBackStack()
                return true
            }
        }

        binding.webView.apply {
            WebViewResolver.webViewUserAgent = settings.userAgentString

            addJavascriptInterface(RepoApi(activity), REPO_API_INTERFACE)
            settings.javaScriptEnabled = true
            settings.userAgentString = USER_AGENT
            settings.domStorageEnabled = true

            loadUrl(url)
        }
    }

    override fun onDestroyView() {
        binding?.webView?.let(::cleanupWebView)
        super.onDestroyView()
    }

    private fun cleanupWebView(webView: WebView) {
        if (isWebViewDestroyed) return
        isWebViewDestroyed = true
        webView.removeJavascriptInterface(REPO_API_INTERFACE)
        webView.stopLoading()
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.destroy()
    }

    companion object {
        private const val TAG = "WebviewFragment"
        private const val WEBVIEW_URL = "webview_url"
        private const val REPO_API_INTERFACE = "RepoApi"
        fun newInstance(webViewUrl: String) =
            Bundle().apply {
                putString(WEBVIEW_URL, webViewUrl)
            }
    }

    private class RepoApi(activity: FragmentActivity?) {
        private val activityRef = WeakReference(activity)

        @JavascriptInterface
        fun installRepo(repoUrl: String) {
            activityRef.get()?.loadRepository(repoUrl)
        }
    }
}
