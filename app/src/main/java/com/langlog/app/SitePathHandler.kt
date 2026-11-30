package com.langlog.app

import android.content.res.AssetManager
import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import java.io.IOException

// Serves assets/site/<path>, as a static web host does: a folder address ("", "family/")
// gets its index.html, and each file its media type.
class SitePathHandler(private val assets: AssetManager) : WebViewAssetLoader.PathHandler {
    override fun handle(path: String): WebResourceResponse? {
        val file = if (path.isEmpty() || path.endsWith("/")) "${path}index.html" else path
        if (file.split('/').any { it == ".." }) return null
        return try {
            val stream = assets.open("$SITE/$file")
            WebResourceResponse(mediaType(file), null, stream)
        } catch (e: IOException) {
            null
        }
    }

    private fun mediaType(file: String): String =
        TYPES[file.substringAfterLast('.', "").lowercase()] ?: "application/octet-stream"

    companion object {
        // The folder under assets/ the workflow unpacks the site into.
        const val SITE = "site"
        private val TYPES = mapOf(
            "html" to "text/html",
            "css" to "text/css",
            "js" to "text/javascript",
            "json" to "application/json",
            "svg" to "image/svg+xml",
            "png" to "image/png",
            "jpg" to "image/jpeg",
            "webp" to "image/webp",
            "xml" to "application/xml",
            "opml" to "text/x-opml",
            "txt" to "text/plain",
            "pdf" to "application/pdf",
            "webmanifest" to "application/manifest+json",
            "woff2" to "font/woff2",
        )
    }
}
