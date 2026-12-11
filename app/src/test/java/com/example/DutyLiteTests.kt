package com.example

import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.ui.DutyLiteScreen
import com.example.ui.theme.DutyLiteTheme
import com.example.webview.DutyUrlPolicy
import com.example.webview.DutyWebUiState
import com.example.webview.DutyWebViewCallbacks
import com.example.webview.DutyWebViewFactory
import com.example.webview.DutyWebViewModel
import com.example.webview.WebViewLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DutyLiteTests {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `fixed website url matches required Duty Lite address`() {
        assertEquals("https://sou121ma.thsite.top/duty/", DutyUrlPolicy.HOME_URL)
        assertTrue(DutyUrlPolicy.isHomeHost(DutyUrlPolicy.HOME_URL))
    }

    @Test
    fun `url policy keeps web links inside WebView, opens device schemes externally, and blocks unsafe schemes`() {
        assertEquals(
            DutyUrlPolicy.UrlAction.LoadInWebView,
            DutyUrlPolicy.classify(Uri.parse("https://sou121ma.thsite.top/duty/schedule")),
        )
        assertEquals(
            DutyUrlPolicy.UrlAction.LoadInWebView,
            DutyUrlPolicy.classify(Uri.parse("https://example.org/help")),
        )
        assertTrue(
            DutyUrlPolicy.classify(Uri.parse("mailto:support@example.com")) is
                DutyUrlPolicy.UrlAction.OpenExternalApp,
        )
        assertTrue(
            DutyUrlPolicy.classify(Uri.parse("tel:+1234567890")) is
                DutyUrlPolicy.UrlAction.OpenExternalApp,
        )
        assertEquals(
            DutyUrlPolicy.UrlAction.Block,
            DutyUrlPolicy.classify(Uri.parse("file:///etc/passwd")),
        )
        assertEquals(
            DutyUrlPolicy.UrlAction.Block,
            DutyUrlPolicy.classify(Uri.parse("javascript:alert(1)")),
        )
        assertEquals(
            DutyUrlPolicy.UrlAction.Block,
            DutyUrlPolicy.classify(Uri.parse("intent://scan/#Intent;end")),
        )
    }

    @Test
    fun `webViewFactory configures MATCH_PARENT dimensions and required settings`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val noopCallbacks =
            object : DutyWebViewCallbacks {
                override fun onPageStarted(url: String?, canGoBack: Boolean) = Unit
                override fun onProgressChanged(progress: Int, canGoBack: Boolean) = Unit
                override fun onPageFinished(url: String?, canGoBack: Boolean) = Unit
                override fun onHistoryUpdated(canGoBack: Boolean) = Unit
                override fun onMainFrameError(failingUrl: String?) = Unit
                override fun onShowFileChooser(
                    filePathCallback: android.webkit.ValueCallback<Array<Uri>>,
                    fileChooserParams: android.webkit.WebChromeClient.FileChooserParams?,
                ): Boolean = false
            }

        val webView = DutyWebViewFactory.create(context, noopCallbacks)

        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, webView.layoutParams.width)
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, webView.layoutParams.height)
        assertTrue(webView.settings.javaScriptEnabled)
        assertTrue(webView.settings.domStorageEnabled)
        assertTrue(webView.settings.useWideViewPort)
        assertTrue(webView.settings.loadWithOverviewMode)
        assertFalse(webView.settings.allowFileAccess)
        assertFalse(webView.settings.displayZoomControls)
    }

    @Test
    fun `viewModel tracks back navigation history, error state, and retry reload target`() {
        val viewModel = DutyWebViewModel()

        assertEquals(DutyUrlPolicy.HOME_URL, viewModel.uiState.value.lastUrl)
        assertFalse(viewModel.uiState.value.canGoBack)

        viewModel.onPageStarted("https://sou121ma.thsite.top/duty/tasks", canGoBack = true)
        assertTrue(viewModel.uiState.value.canGoBack)

        viewModel.onPageFinished("https://sou121ma.thsite.top/duty/tasks", canGoBack = true)
        assertEquals(WebViewLoadState.Ready, viewModel.uiState.value.loadState)

        viewModel.onLoadError("https://sou121ma.thsite.top/duty/tasks")
        assertTrue(viewModel.uiState.value.loadState is WebViewLoadState.Error)

        val retryTarget = viewModel.onRetryRequested()
        assertEquals("https://sou121ma.thsite.top/duty/tasks", retryTarget)
        assertTrue(viewModel.uiState.value.loadState is WebViewLoadState.Loading)
    }

    @Test
    fun `offline error screen renders and triggers retry callback on tap`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val stubWebView = WebView(context)
        var retryTapped = false

        composeTestRule.setContent {
            DutyLiteTheme {
                DutyLiteScreen(
                    uiState =
                        DutyWebUiState(
                            loadState = WebViewLoadState.Error(DutyUrlPolicy.HOME_URL),
                            canGoBack = false,
                        ),
                    webViewProvider = { stubWebView },
                    onNavigateBack = {},
                    onRetry = { retryTapped = true },
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("offline_error_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("retry_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertTrue(retryTapped)
    }
}
