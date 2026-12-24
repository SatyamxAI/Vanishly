package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.example.BuildConfig

object DeveloperInfo {
    const val DEVELOPER_NAME = "Satyam"
    const val SUPPORT_EMAIL = "dev.satyam@proton.me"
    const val UPI_ID = "satyamnayak@jio"
    const val KOFI_URL = "https://ko-fi.com/devsatyam"
    const val GITHUB_URL = "https://github.com/SatyamxAI/vanishly"
    const val RELEASES_URL = "https://github.com/SatyamxAI/vanishly/releases/latest"
    const val GITHUB_LATEST_RELEASE_API =
        "https://api.github.com/repos/SatyamxAI/vanishly/releases/latest"

    fun buildUpiPayUri(): Uri {
        return Uri.Builder()
            .scheme("upi")
            .authority("pay")
            .appendQueryParameter("pa", UPI_ID)
            .appendQueryParameter("pn", DEVELOPER_NAME)
            .appendQueryParameter("cu", "INR")
            .appendQueryParameter("tn", "Support Vanishly")
            .build()
    }

    /**
     * Launches Android's native resolver directly (no createChooser wrapper) so users see
     * all installed UPI apps (GPay, PhonePe, Paytm, BHIM, etc.) along with Just once / Always.
     */
    fun openUpiPayment(context: Context): Boolean {
        val upiIntent = Intent(Intent.ACTION_VIEW, buildUpiPayUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(upiIntent)
            true
        }.getOrDefault(false)
    }

    fun copyUpiId(context: Context): Boolean {
        return runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Vanishly UPI ID", UPI_ID))
            true
        }.getOrDefault(false)
    }

    fun openUrl(context: Context, url: String): Boolean {
        if (url.isBlank()) return false
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun sendBugReport(context: Context): Boolean {
        val subject = "Vanishly Bug Report (v${BuildConfig.VERSION_NAME})"
        val body = buildString {
            appendLine("Describe the issue:")
            appendLine()
            appendLine("---")
            appendLine("App: Vanishly ${BuildConfig.VERSION_NAME}")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        }
        val mailIntent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            putExtra(Intent.EXTRA_EMAIL, arrayOf(SUPPORT_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(Intent.createChooser(mailIntent, "Report a bug").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            true
        }.getOrDefault(false)
    }
}
