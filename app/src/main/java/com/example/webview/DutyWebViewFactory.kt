package com.example.webview

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import com.example.R

interface DutyWebViewCallbacks {
    fun onPageStarted(url: String?, canGoBack: Boolean)
    fun onProgressChanged(progress: Int, canGoBack: Boolean)
    fun onPageFinished(url: String?, canGoBack: Boolean)
    fun onHistoryUpdated(canGoBack: Boolean)
    fun onMainFrameError(failingUrl: String?)
    fun onShowFileChooser(
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: WebChromeClient.FileChooserParams?,
    ): Boolean
}

object DutyWebViewFactory {

    @SuppressLint("SetJavaScriptEnabled")
    fun create(
        context: Context,
        callbacks: DutyWebViewCallbacks,
    ): WebView {
        val webView =
            WebView(context).apply {
                layoutParams =
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                setPadding(0, 0, 0, 0)
                scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
                overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                isFocusable = true
                isFocusableInTouchMode = true
            }

        configureSettings(webView)
        configureCookies(webView)

        webView.webViewClient =
            object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest,
                ): Boolean {
                    return handleUrlAction(context, request.url)
                }

                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    callbacks.onPageStarted(url, view.canGoBack())
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    super.onPageFinished(view, url)
                    CookieManager.getInstance().flush()
                    callbacks.onPageFinished(url, view.canGoBack())
                }

                override fun doUpdateVisitedHistory(
                    view: WebView,
                    url: String?,
                    isReload: Boolean,
                ) {
                    super.doUpdateVisitedHistory(view, url, isReload)
                    callbacks.onHistoryUpdated(view.canGoBack())
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: WebResourceError,
                ) {
                    super.onReceivedError(view, request, error)
                    if (request.isForMainFrame) {
                        callbacks.onMainFrameError(request.url?.toString())
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView,
                    detail: RenderProcessGoneDetail,
                ): Boolean {
                    callbacks.onMainFrameError(view.url ?: DutyUrlPolicy.HOME_URL)
                    return true
                }
            }

        webView.webChromeClient =
            object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    super.onProgressChanged(view, newProgress)
                    callbacks.onProgressChanged(newProgress, view.canGoBack())
                }

                override fun onShowFileChooser(
                    webView: WebView,
                    filePathCallback: ValueCallback<Array<Uri>>,
                    fileChooserParams: FileChooserParams?,
                ): Boolean {
                    return callbacks.onShowFileChooser(filePathCallback, fileChooserParams)
                }

                override fun onCreateWindow(
                    view: WebView,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: Message?,
                ): Boolean {
                    // Route target="_blank" links into the same WebView instead of opening Chrome.
                    val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                    val tempWebView = WebView(context)
                    tempWebView.webViewClient =
                        object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                popupView: WebView,
                                request: WebResourceRequest,
                            ): Boolean {
                                val targetUri = request.url
                                when (val action = DutyUrlPolicy.classify(targetUri)) {
                                    DutyUrlPolicy.UrlAction.LoadInWebView -> {
                                        view.loadUrl(targetUri.toString())
                                    }
                                    is DutyUrlPolicy.UrlAction.OpenExternalApp -> {
                                        openExternalUri(context, action.uri)
                                    }
                                    DutyUrlPolicy.UrlAction.Block -> Unit
                                }
                                popupView.destroy()
                                return true
                            }
                        }
                    transport.webView = tempWebView
                    resultMsg.sendToTarget()
                    return true
                }
            }

        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            handleDownload(context, url, userAgent, contentDisposition, mimeType)
        }

        return webView
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureSettings(webView: WebView) {
        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            @Suppress("DEPRECATION")
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = false
            displayZoomControls = false
            setSupportZoom(false)
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            cacheMode = WebSettings.LOAD_DEFAULT
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW

            // Security hardening: disallow arbitrary local file access while keeping
            // content:// URI support for system file picker uploads.
            allowFileAccess = false
            allowContentAccess = true
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                safeBrowsingEnabled = true
            }
        }
    }

    private fun configureCookies(webView: WebView) {
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)
    }

    private fun handleUrlAction(context: Context, uri: Uri?): Boolean {
        return when (val action = DutyUrlPolicy.classify(uri)) {
            DutyUrlPolicy.UrlAction.LoadInWebView -> false
            is DutyUrlPolicy.UrlAction.OpenExternalApp -> {
                openExternalUri(context, action.uri)
                true
            }
            DutyUrlPolicy.UrlAction.Block -> true
        }
    }

    private fun openExternalUri(context: Context, uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                context,
                context.getString(R.string.external_link_unavailable),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    private fun handleDownload(
        context: Context,
        url: String?,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
    ) {
        if (url.isNullOrBlank()) return
        val uri = Uri.parse(url)
        val scheme = uri.scheme?.lowercase()

        if (scheme == "https" || scheme == "http") {
            try {
                val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                val request =
                    DownloadManager.Request(uri).apply {
                        setMimeType(mimeType)
                        CookieManager.getInstance().getCookie(url)?.let { cookie ->
                            addRequestHeader("Cookie", cookie)
                        }
                        if (!userAgent.isNullOrBlank()) {
                            addRequestHeader("User-Agent", userAgent)
                        }
                        setTitle(fileName)
                        setNotificationVisibility(
                            DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED,
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            setDestinationInExternalPublicDir(
                                Environment.DIRECTORY_DOWNLOADS,
                                fileName,
                            )
                        } else {
                            setDestinationInExternalFilesDir(
                                context,
                                Environment.DIRECTORY_DOWNLOADS,
                                fileName,
                            )
                        }
                    }

                val downloadManager =
                    context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                if (downloadManager != null) {
                    downloadManager.enqueue(request)
                    Toast.makeText(
                        context,
                        context.getString(R.string.download_started),
                        Toast.LENGTH_SHORT,
                    ).show()
                    return
                }
            } catch (_: Exception) {
                // Fall back to external viewer below if DownloadManager cannot handle the request.
            }
        }

        if (scheme == "https" || scheme == "http") {
            openExternalUri(context, uri)
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.download_failed),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
}
