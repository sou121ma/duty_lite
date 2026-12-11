package com.example

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.DutyLiteScreen
import com.example.ui.theme.DutyLiteTheme
import com.example.webview.DutyUrlPolicy
import com.example.webview.DutyWebViewCallbacks
import com.example.webview.DutyWebViewFactory
import com.example.webview.DutyWebViewModel
import com.example.webview.NetworkStatus

class MainActivity : ComponentActivity() {

    private val viewModel: DutyWebViewModel by viewModels()

    private var webView: WebView? = null
    private var filePathCallback: ValueCallback<Array<Uri>>? = null

    private val fileChooserLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val callback = filePathCallback
            filePathCallback = null
            if (callback == null) return@registerForActivityResult

            val selectedUris = extractSelectedUris(result.resultCode, result.data)
            callback.onReceiveValue(selectedUris)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureDisplayCutoutAndImmersiveMode()

        val activeWebView = getOrCreateWebView()
        if (savedInstanceState != null) {
            activeWebView.restoreState(savedInstanceState)
            viewModel.onNavigationHistoryChanged(activeWebView.canGoBack())
        } else {
            loadUrlOrShowOfflineError(activeWebView, DutyUrlPolicy.HOME_URL)
        }

        setContent {
            DutyLiteTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                DutyLiteScreen(
                    uiState = uiState,
                    webViewProvider = { getOrCreateWebView() },
                    onNavigateBack = {
                        val currentWebView = webView
                        if (currentWebView != null && currentWebView.canGoBack()) {
                            currentWebView.goBack()
                            viewModel.onNavigationHistoryChanged(currentWebView.canGoBack())
                        }
                    },
                    onRetry = {
                        val targetUrl = viewModel.onRetryRequested()
                        loadUrlOrShowOfflineError(getOrCreateWebView(), targetUrl)
                    },
                )
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersiveSystemBars()
        }
    }

    override fun onResume() {
        super.onResume()
        webView?.onResume()
        applyImmersiveSystemBars()
    }

    override fun onPause() {
        webView?.onPause()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView?.saveState(outState)
    }

    override fun onDestroy() {
        filePathCallback?.onReceiveValue(null)
        filePathCallback = null
        webView?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            view.stopLoading()
            view.destroy()
        }
        webView = null
        super.onDestroy()
    }

    private fun getOrCreateWebView(): WebView {
        return webView ?: DutyWebViewFactory.create(
            context = this,
            callbacks =
                object : DutyWebViewCallbacks {
                    override fun onPageStarted(url: String?, canGoBack: Boolean) {
                        viewModel.onPageStarted(url, canGoBack)
                    }

                    override fun onProgressChanged(progress: Int, canGoBack: Boolean) {
                        viewModel.onProgressChanged(progress, canGoBack)
                    }

                    override fun onPageFinished(url: String?, canGoBack: Boolean) {
                        viewModel.onPageFinished(url, canGoBack)
                    }

                    override fun onHistoryUpdated(canGoBack: Boolean) {
                        viewModel.onNavigationHistoryChanged(canGoBack)
                    }

                    override fun onMainFrameError(failingUrl: String?) {
                        viewModel.onLoadError(failingUrl)
                    }

                    override fun onShowFileChooser(
                        filePathCallback: ValueCallback<Array<Uri>>,
                        fileChooserParams: WebChromeClient.FileChooserParams?,
                    ): Boolean {
                        return launchFileChooser(filePathCallback, fileChooserParams)
                    }
                },
        ).also { created ->
            webView = created
        }
    }

    private fun loadUrlOrShowOfflineError(targetWebView: WebView, url: String) {
        if (!NetworkStatus.isConnected(this)) {
            viewModel.onLoadError(url)
            return
        }
        targetWebView.loadUrl(url)
    }

    private fun launchFileChooser(
        callback: ValueCallback<Array<Uri>>,
        params: WebChromeClient.FileChooserParams?,
    ): Boolean {
        filePathCallback?.onReceiveValue(null)
        filePathCallback = callback

        val chooserIntent =
            try {
                params?.createIntent()?.apply {
                    if (params.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    }
                } ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
            } catch (_: Exception) {
                Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
            }

        return try {
            fileChooserLauncher.launch(chooserIntent)
            true
        } catch (_: ActivityNotFoundException) {
            filePathCallback?.onReceiveValue(null)
            filePathCallback = null
            false
        }
    }

    private fun extractSelectedUris(resultCode: Int, data: Intent?): Array<Uri>? {
        if (resultCode != Activity.RESULT_OK || data == null) return null

        val clipData = data.clipData
        if (clipData != null && clipData.itemCount > 0) {
            return Array(clipData.itemCount) { index -> clipData.getItemAt(index).uri }
        }

        val singleUri = data.data
        return if (singleUri != null) {
            arrayOf(singleUri)
        } else {
            WebChromeClient.FileChooserParams.parseResult(resultCode, data)
        }
    }

    private fun configureDisplayCutoutAndImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes =
                window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                        } else {
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                        }
                }
        }
        applyImmersiveSystemBars()
    }

    private fun applyImmersiveSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}
