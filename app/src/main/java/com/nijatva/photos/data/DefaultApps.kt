package com.nijatva.photos.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.provider.MediaStore
import androidx.annotation.StringRes
import com.nijatva.photos.R

/**
 * The roles this app can hand over to another app, and the user's choice for each.
 *
 * <p>Choices are package names in this app's own SharedPreferences: no ContentProvider, no
 * account, no telemetry. A choice is a hint, not a contract - if the app is uninstalled or
 * disabled the caller falls back to the system chooser, which is why [startIn] and [launch]
 * return a boolean instead of throwing.
 */
enum class DefaultRole(
    val key: String,
    @StringRes val titleRes: Int,
    @StringRes val emptyRes: Int,
    @StringRes val groupRes: Int
) {
    MUSIC_PLAYER("music_player", R.string.role_music_player, R.string.role_ask_every_time, R.string.default_apps_section_media),
    VIDEO_PLAYER("video_player", R.string.role_video_player, R.string.role_ask_every_time, R.string.default_apps_section_media),
    CAMERA("camera", R.string.role_camera, R.string.role_ask_every_time, R.string.default_apps_section_capture),
    RECORDER("recorder", R.string.role_recorder, R.string.role_ask_every_time, R.string.default_apps_section_capture),
    PHOTO_EDITOR("photo_editor", R.string.role_photo_editor, R.string.role_ask_every_time, R.string.default_apps_section_create),
    DOCUMENT_VIEWER("document_viewer", R.string.role_document_viewer, R.string.role_ask_every_time, R.string.default_apps_section_create),
    BACKUP("backup", R.string.role_backup, R.string.role_offline_only, R.string.default_apps_section_cloud)
}

/** One installed app that can take a role. */
data class AppChoice(
    val packageName: String,
    val label: String,
    val icon: Drawable?
)

object DefaultApps {

    private const val FILE = "nijatva_default_apps"

    /** The intent that defines a role: what an app must be able to handle to be offered. */
    fun intentFor(role: DefaultRole): Intent = when (role) {
        DefaultRole.MUSIC_PLAYER -> Intent(Intent.ACTION_VIEW).apply { type = "audio/*" }
        DefaultRole.VIDEO_PLAYER -> Intent(Intent.ACTION_VIEW).apply { type = "video/*" }
        DefaultRole.PHOTO_EDITOR -> Intent(Intent.ACTION_EDIT).apply { type = "image/*" }
        DefaultRole.CAMERA -> Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        DefaultRole.RECORDER -> Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION)
        DefaultRole.DOCUMENT_VIEWER -> Intent(Intent.ACTION_VIEW).apply { type = "application/pdf" }
        DefaultRole.BACKUP -> Intent(Intent.ACTION_SEND).apply { type = "image/*" }
    }

    /** Every installed app that can take this role, ours excluded, sorted by name. */
    fun installed(context: Context, role: DefaultRole): List<AppChoice> {
        val pm = context.packageManager
        val found = try {
            pm.queryIntentActivities(intentFor(role), PackageManager.MATCH_DEFAULT_ONLY)
        } catch (e: Exception) {
            emptyList()
        }
        return found
            .mapNotNull { it.activityInfo?.packageName }
            .distinct()
            .filter { it != context.packageName }
            .map { pkg ->
                AppChoice(
                    packageName = pkg,
                    label = runCatching {
                        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                    }.getOrDefault(pkg),
                    icon = runCatching { pm.getApplicationIcon(pkg) }.getOrNull()
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    /* ---------------- persistence ---------------- */

    fun saved(context: Context, role: DefaultRole): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(role.key, null)

    fun set(context: Context, role: DefaultRole, pkg: String?) {
        val edit = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
        if (pkg == null) edit.remove(role.key) else edit.putString(role.key, pkg)
        edit.apply()
    }

    /** The saved app's name, or null when the role is on "ask every time". */
    fun savedLabel(context: Context, role: DefaultRole): String? {
        val pkg = saved(context, role) ?: return null
        val pm = context.packageManager
        return runCatching {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrNull()
    }

    fun savedIcon(context: Context, role: DefaultRole): Drawable? {
        val pkg = saved(context, role) ?: return null
        return runCatching { context.packageManager.getApplicationIcon(pkg) }.getOrNull()
    }

    /** True when the saved app is still installed and enabled. */
    fun savedIsUsable(context: Context, role: DefaultRole): Boolean {
        val pkg = saved(context, role) ?: return false
        return isUsable(context, pkg)
    }

    fun isUsable(context: Context, pkg: String): Boolean = try {
        val info = context.packageManager.getApplicationInfo(pkg, 0)
        info.enabled && context.packageManager.getLaunchIntentForPackage(pkg) != null
    } catch (e: Exception) {
        false
    }

    /* ---------------- launching ---------------- */

    /** Starts [intent] in [pkg] only. False when it is gone, disabled or cannot handle it. */
    fun startIn(context: Context, pkg: String, intent: Intent): Boolean {
        if (!isUsable(context, pkg)) return false
        return runCatching {
            context.startActivity(Intent(intent).setPackage(pkg))
            true
        }.getOrDefault(false)
    }

    /**
     * The user's saved app for this role, else the system chooser. False only when nothing on
     * the device can handle the intent at all, so the caller can say so instead of crashing.
     */
    fun launch(context: Context, role: DefaultRole, intent: Intent): Boolean {
        val pkg = saved(context, role)
        if (pkg != null && startIn(context, pkg, intent)) return true
        return runCatching {
            context.startActivity(Intent.createChooser(intent, null))
            true
        }.getOrDefault(false)
    }
}
