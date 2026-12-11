package com.example.webview

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed interface WebViewLoadState {
    data class Loading(val progress: Int = 0) : WebViewLoadState
    data object Ready : WebViewLoadState
    data class Error(val failingUrl: String) : WebViewLoadState
}

data class DutyWebUiState(
    val loadState: WebViewLoadState = WebViewLoadState.Loading(0),
    val canGoBack: Boolean = false,
    val lastUrl: String = DutyUrlPolicy.HOME_URL,
)

class DutyWebViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(DutyWebUiState())
    val uiState: StateFlow<DutyWebUiState> = _uiState.asStateFlow()

    fun onPageStarted(url: String?, canGoBack: Boolean) {
        val safeUrl = url?.takeIf { it.isNotBlank() && it != "about:blank" } ?: _uiState.value.lastUrl
        _uiState.update { state ->
            state.copy(
                loadState = WebViewLoadState.Loading(progress = 10),
                canGoBack = canGoBack,
                lastUrl = safeUrl,
            )
        }
    }

    fun onProgressChanged(progress: Int, canGoBack: Boolean) {
        _uiState.update { state ->
            val nextLoadState =
                when (state.loadState) {
                    is WebViewLoadState.Error -> state.loadState
                    else ->
                        if (progress >= 100) {
                            WebViewLoadState.Ready
                        } else {
                            WebViewLoadState.Loading(progress.coerceIn(0, 100))
                        }
                }
            state.copy(
                loadState = nextLoadState,
                canGoBack = canGoBack,
            )
        }
    }

    fun onPageFinished(url: String?, canGoBack: Boolean) {
        val safeUrl = url?.takeIf { it.isNotBlank() && it != "about:blank" } ?: _uiState.value.lastUrl
        _uiState.update { state ->
            val nextLoadState =
                if (state.loadState is WebViewLoadState.Error) {
                    state.loadState
                } else {
                    WebViewLoadState.Ready
                }
            state.copy(
                loadState = nextLoadState,
                canGoBack = canGoBack,
                lastUrl = safeUrl,
            )
        }
    }

    fun onNavigationHistoryChanged(canGoBack: Boolean) {
        _uiState.update { it.copy(canGoBack = canGoBack) }
    }

    fun onLoadError(failingUrl: String?) {
        val targetUrl =
            failingUrl?.takeIf { it.isNotBlank() && it != "about:blank" } ?: _uiState.value.lastUrl
        _uiState.update { state ->
            state.copy(
                loadState = WebViewLoadState.Error(failingUrl = targetUrl),
                lastUrl = targetUrl,
            )
        }
    }

    fun onRetryRequested(): String {
        val targetUrl =
            when (val current = _uiState.value.loadState) {
                is WebViewLoadState.Error -> current.failingUrl
                else -> _uiState.value.lastUrl
            }.ifBlank { DutyUrlPolicy.HOME_URL }

        _uiState.update { state ->
            state.copy(
                loadState = WebViewLoadState.Loading(progress = 0),
                lastUrl = targetUrl,
            )
        }
        return targetUrl
    }
}
