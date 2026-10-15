package com.example.recetario.core.image

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri

object GeminiApp {

    const val PACKAGE = "com.google.android.apps.bard"
    private const val STORE_URL = "https://play.google.com/store/apps/details?id=$PACKAGE"
    private const val IMAGE_TYPE = "image/webp"

    fun isInstalled(context: Context): Boolean = context.packageManager.getLaunchIntentForPackage(PACKAGE) != null

    fun copyToClipboard(context: Context, label: String, text: String) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun open(context: Context): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(PACKAGE) ?: return false
        return start(context, intent)
    }

    fun shareImage(context: Context, image: Uri, prompt: String): Boolean = start(
        context,
        Intent(Intent.ACTION_SEND)
            .setPackage(PACKAGE)
            .setType(IMAGE_TYPE)
            .putExtra(Intent.EXTRA_STREAM, image)
            .putExtra(Intent.EXTRA_TEXT, prompt)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .apply { clipData = ClipData.newRawUri(null, image) },
    )

    fun openStore(context: Context): Boolean = start(context, Intent(Intent.ACTION_VIEW, STORE_URL.toUri()))

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}
