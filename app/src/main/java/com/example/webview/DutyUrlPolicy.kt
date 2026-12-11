package com.example.webview

import android.net.Uri
import java.net.URI

/**
 * Navigation and security policy for Duty Lite's WebView wrapper.
 *
 * Ensures standard web pages remain inside the standalone app experience instead of
 * unnecessarily opening an external browser, routes device-native action schemes
 * (tel, mailto, sms, geo) to system handlers, and blocks unsafe URL schemes.
 */
object DutyUrlPolicy {
    const val HOME_URL = "https://sou121ma.thsite.top/duty/"
    const val ALLOWED_HOST = "sou121ma.thsite.top"

    private val externalActionSchemes = setOf("tel", "mailto", "sms", "smsto", "geo")
    private val blockedSchemes = setOf("file", "content", "javascript", "intent", "data")

    sealed interface UrlAction {
        data object LoadInWebView : UrlAction
        data class OpenExternalApp(val uri: Uri) : UrlAction
        data object Block : UrlAction
    }

    sealed interface UrlDecision {
        data object LoadInWebView : UrlDecision
        data class OpenExternalApp(val rawUrl: String) : UrlDecision
        data object Block : UrlDecision
    }

    fun classifyUrl(rawUrl: String?): UrlDecision {
        if (rawUrl.isNullOrBlank()) return UrlDecision.Block
        val parsed =
            try {
                URI(rawUrl.trim())
            } catch (_: Exception) {
                return UrlDecision.Block
            }

        val scheme = parsed.scheme?.lowercase() ?: return UrlDecision.Block

        if (scheme in blockedSchemes) {
            return UrlDecision.Block
        }

        if (scheme in externalActionSchemes) {
            return UrlDecision.OpenExternalApp(rawUrl.trim())
        }

        return when (scheme) {
            "https" -> UrlDecision.LoadInWebView
            "http" -> {
                val host = parsed.host?.lowercase()
                if (host == ALLOWED_HOST || host?.endsWith(".$ALLOWED_HOST") == true) {
                    UrlDecision.LoadInWebView
                } else {
                    UrlDecision.OpenExternalApp(rawUrl.trim())
                }
            }
            "about" -> {
                if (parsed.schemeSpecificPart == "blank") {
                    UrlDecision.LoadInWebView
                } else {
                    UrlDecision.Block
                }
            }
            else -> UrlDecision.Block
        }
    }

    fun classify(uri: Uri?): UrlAction {
        if (uri == null) return UrlAction.Block
        return when (classifyUrl(uri.toString())) {
            UrlDecision.LoadInWebView -> UrlAction.LoadInWebView
            is UrlDecision.OpenExternalApp -> UrlAction.OpenExternalApp(uri)
            UrlDecision.Block -> UrlAction.Block
        }
    }

    fun isHomeHost(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host =
            try {
                URI(url.trim()).host?.lowercase()
            } catch (_: Exception) {
                null
            } ?: return false
        return host == ALLOWED_HOST || host.endsWith(".$ALLOWED_HOST")
    }
}
