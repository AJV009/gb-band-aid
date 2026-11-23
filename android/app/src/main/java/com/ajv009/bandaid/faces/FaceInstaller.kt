package com.ajv009.bandaid.faces

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException

/** Downloads a face package and hands it to Gadgetbridge's file installer; the user confirms the install there. */
class FaceInstaller(private val context: Context, private val hub: FacesHub, private val client: ZeppClient, private val gbPackage: () -> String?) {
    /** Result of [install]. */
    enum class Result { OPENED, FAILED, BROKEN, RATE_LIMITED }

    /** Downloads [face] (using [ZeppFace.downloadUrl], or looking it up) and opens the installer. */
    suspend fun install(face: ZeppFace): Result = try {
        val url = face.downloadUrl ?: hub.detail(face).downloadUrl
        if (url == null || !allowedUrl(url)) return Result.FAILED
        val bytes = client.download(url)
        if (!looksLikeZip(bytes)) return Result.BROKEN
        val dir = File(context.cacheDir, "faces").apply { mkdirs() }
        val file = File(dir, "${face.builtinId}.zip")
        val tmp = File(dir, "${face.builtinId}.zip.part")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(file)) { file.writeBytes(bytes); tmp.delete() }
        open(file)
        Result.OPENED
    } catch (e: RateLimitedException) {
        Result.RATE_LIMITED
    } catch (e: IOException) {
        Result.FAILED
    }

    private fun open(file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.faces", file)
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/zip")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        val pkg = gbPackage()
        if (pkg != null) {
            try {
                context.startActivity(Intent(view).setComponent(ComponentName(pkg, INSTALLER)))
                return
            } catch (e: ActivityNotFoundException) {
                // This Gadgetbridge build has no installer activity; let the user pick one below
            } catch (e: SecurityException) {
                // Not exported in this build
            }
        }
        context.startActivity(Intent.createChooser(view, "Install face with").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    companion object {
        const val INSTALLER = "nodomain.freeyourgadget.gadgetbridge.activities.install.FileInstallerActivity"

        /** Only Zepp's own store CDN over https is downloaded from. */
        fun allowedUrl(url: String) = url.startsWith("https://store-cdn.zepp.com/")

        /** A zip starts with `PK\u0003\u0004`. */
        fun looksLikeZip(b: ByteArray) = b.size > 4 && b[0] == 0x50.toByte() && b[1] == 0x4B.toByte() && b[2] == 3.toByte() && b[3] == 4.toByte()
    }
}
