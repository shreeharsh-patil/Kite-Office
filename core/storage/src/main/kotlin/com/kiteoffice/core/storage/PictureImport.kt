package com.kiteoffice.core.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class ImportedPicture(val bytes: ByteArray, val extension: String, val width: Int, val height: Int)

/** Prepares a picked picture for a document: upright, a sensible size, and in a format every office program reads. */
object PictureImport {
    private const val MAX_SIDE = 2400

    fun read(context: Context, uri: Uri): ImportedPicture? = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.let(::prepare)

    fun prepare(bytes: ByteArray): ImportedPicture? {
        val info = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, info)
        if (info.outWidth <= 0 || info.outHeight <= 0) return null
        val turn = runCatching {
            when (ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) { 3 -> 180f; 6 -> 90f; 8 -> 270f; else -> 0f }
        }.getOrDefault(0f)
        val longest = maxOf(info.outWidth, info.outHeight)
        val plain = info.outMimeType == "image/jpeg" || info.outMimeType == "image/png" || info.outMimeType == "image/gif"
        if (plain && turn == 0f && longest <= MAX_SIDE) return ImportedPicture(bytes, if (info.outMimeType == "image/jpeg") "jpg" else info.outMimeType.substringAfter('/'), info.outWidth, info.outHeight)
        var sample = 1
        while (longest / (sample * 2) >= MAX_SIDE) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val scale = (MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height)).coerceAtMost(1f)
        val ready = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postScale(scale, scale); postRotate(turn) }, true)
        val out = ByteArrayOutputStream()
        val clear = ready.hasAlpha()
        ready.compress(if (clear) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 88, out)
        return ImportedPicture(out.toByteArray(), if (clear) "png" else "jpg", ready.width, ready.height)
    }
}
