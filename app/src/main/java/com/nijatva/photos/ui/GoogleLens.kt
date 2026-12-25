package com.nijatva.photos.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast

/**
 * Google Lens hand-off.
 *
 * <p>There is no public Lens API, so this tries the installed apps in the order that gives
 * the shortest path to a result:
 *
 * <ol>
 *   <li>the <b>Lens app</b> (com.google.ar.lens), which takes the picture directly;</li>
 *   <li>the <b>Google app</b> (com.google.android.googlequicksearchbox), which offers Lens
 *       for a shared image;</li>
 *   <li>any other installed app whose name contains "Lens";</li>
 *   <li>the system chooser, so nothing is silently lost;</li>
 *   <li>lens.google.com in the browser, where the photo can be picked by hand.</li>
 * </ol>
 *
 * <p>Nothing is uploaded by this app: the chosen app receives a content:// Uri and does the
 * upload itself. The manifest declares both packages in <queries>, so they are visible on
 * Android 11 and later.
 */
object GoogleLens {

    /** The standalone Lens app. */
    private const val LENS_APP = "com.google.ar.lens"

    /** The Google app, which carries Lens inside it. */
    private const val GOOGLE_APP = "com.google.android.googlequicksearchbox"

    fun isInstalled(context: Context, pkg: String): Boolean = try {
        context.packageManager.getApplicationInfo(pkg, 0).enabled
    } catch (e: Exception) {
        false
    }

    /** True when either the Lens app or the Google app is present. */
    fun isReady(context: Context): Boolean =
        isInstalled(context, LENS_APP) || isInstalled(context, GOOGLE_APP)

    fun open(context: Context, uri: String, mime: String?): Boolean {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime?.takeIf { it.startsWith("image/") } ?: "image/*"
            putExtra(Intent.EXTRA_STREAM, Uri.parse(uri))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        // 1) the Lens app itself
        if (isInstalled(context, LENS_APP) && startIn(context, send, LENS_APP)) return true

        // 2) the Google app
        if (isInstalled(context, GOOGLE_APP) && startIn(context, send, GOOGLE_APP)) return true

        // 3) any app that calls itself Lens
        val pm = context.packageManager
        val named = runCatching {
            pm.queryIntentActivities(send, PackageManager.MATCH_DEFAULT_ONLY)
                .firstOrNull { it.loadLabel(pm).contains("lens", ignoreCase = true) }
                ?.activityInfo?.packageName
        }.getOrNull()
        if (named != null && startIn(context, send, named)) return true

        // 4) the system chooser
        if (runCatching {
                context.startActivity(Intent.createChooser(send, "Search with Lens"))
            }.isSuccess
        ) return true

        // 5) the Lens web page
        val opened = runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://lens.google.com/"))
            )
            true
        }.getOrDefault(false)

        if (!opened) {
            Toast.makeText(
                context,
                "Install Google Lens or the Google app to search this photo",
                Toast.LENGTH_LONG
            ).show()
        }
        return opened
    }

    private fun startIn(context: Context, intent: Intent, pkg: String): Boolean =
        runCatching { context.startActivity(Intent(intent).setPackage(pkg)) }.isSuccess
}
