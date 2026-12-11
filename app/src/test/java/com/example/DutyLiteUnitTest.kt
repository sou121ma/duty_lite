package com.example

import com.example.webview.DutyUrlPolicy
import com.example.webview.DutyWebViewModel
import com.example.webview.WebViewLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DutyLiteUnitTest {

    @Test
    fun `fixed website url matches required Duty Lite address`() {
        assertEquals("https://sou121ma.thsite.top/duty/", DutyUrlPolicy.HOME_URL)
        assertTrue(DutyUrlPolicy.isHomeHost(DutyUrlPolicy.HOME_URL))
        assertFalse(DutyUrlPolicy.isHomeHost("https://other.example.com/duty/"))
    }

    @Test
    fun `url policy keeps web links inside WebView, opens device schemes externally, and blocks unsafe schemes`() {
        assertEquals(
            DutyUrlPolicy.UrlDecision.LoadInWebView,
            DutyUrlPolicy.classifyUrl("https://sou121ma.thsite.top/duty/schedule"),
        )
        assertEquals(
            DutyUrlPolicy.UrlDecision.LoadInWebView,
            DutyUrlPolicy.classifyUrl("https://example.org/help"),
        )
        assertTrue(
            DutyUrlPolicy.classifyUrl("mailto:support@example.com") is
                DutyUrlPolicy.UrlDecision.OpenExternalApp,
        )
        assertTrue(
            DutyUrlPolicy.classifyUrl("tel:+1234567890") is
                DutyUrlPolicy.UrlDecision.OpenExternalApp,
        )
        assertEquals(
            DutyUrlPolicy.UrlDecision.Block,
            DutyUrlPolicy.classifyUrl("file:///etc/passwd"),
        )
        assertEquals(
            DutyUrlPolicy.UrlDecision.Block,
            DutyUrlPolicy.classifyUrl("javascript:alert(1)"),
        )
        assertEquals(
            DutyUrlPolicy.UrlDecision.Block,
            DutyUrlPolicy.classifyUrl("intent://scan/#Intent;end"),
        )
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
}
