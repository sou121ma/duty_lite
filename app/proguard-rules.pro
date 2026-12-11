# Keep WebView client callbacks and Activity/ViewModel classes intact during R8 shrinking
-keepattributes *Annotation*
-keepclassmembers class * extends android.webkit.WebViewClient {
    public *;
}
-keepclassmembers class * extends android.webkit.WebChromeClient {
    public *;
}
