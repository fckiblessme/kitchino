package com.kitchino.app.warehouse.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.IOException
import java.util.UUID

private const val MAX_IMAGE_SIDE = 1280

private const val JPEG_QUALITY = 85

object RecipeImages {

    private const val DIR = "recipe_images"

    fun directory(context: Context): File =
        File(context.filesDir, DIR).apply { mkdirs() }

    fun file(context: Context, name: String): File = File(directory(context), name)

    fun installDefault(context: Context, assetName: String): String? {
        val name = assetName.substringAfterLast('/')
        if (name.isEmpty()) return null
        val target = file(context, name)
        if (target.exists() && target.length() > 0L) {
            return name
        }
        return try {
            context.assets.open(assetName).use { input ->
                target.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            if (target.length() > 0L) name else null
        } catch (e: IOException) {
            null
        }
    }

    fun import(context: Context, uri: Uri): String? {
        return try {
            val bitmap = decodeScaled(context, uri) ?: return null
            val oriented = applyOrientation(context, uri, bitmap)
            val name = "${UUID.randomUUID()}.jpg"
            val target = file(context, name)
            target.outputStream().use { output ->
                oriented.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
            }
            if (oriented !== bitmap) {
                oriented.recycle()
            }
            bitmap.recycle()
            if (target.length() > 0) name else null
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    fun delete(context: Context, name: String?) {
        if (name.isNullOrBlank()) return
        try {
            file(context, name).delete()
        } catch (e: IOException) {
        }
    }

    fun deleteOrphans(context: Context, keep: Set<String>): Int {
        val files = directory(context).listFiles() ?: return 0
        var removed = 0
        for (file in files) {
            if (!file.isFile) continue
            if (file.name in keep) continue
            if (file.delete()) removed += 1
        }
        return removed
    }

    private fun decodeScaled(context: Context, uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateSampleSize(bounds.outWidth, bounds.outHeight)
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, options)
        } ?: return null

        val scaled = scaleDown(decoded)
        if (scaled !== decoded) {
            decoded.recycle()
        }
        return scaled
    }

    private fun calculateSampleSize(width: Int, height: Int): Int {
        var sample = 1
        var longest = maxOf(width, height)
        while (longest / 2 >= MAX_IMAGE_SIDE) {
            longest /= 2
            sample *= 2
        }
        return sample
    }

    private fun scaleDown(source: Bitmap): Bitmap {
        val longest = maxOf(source.width, source.height)
        if (longest <= MAX_IMAGE_SIDE) return source
        val ratio = MAX_IMAGE_SIDE.toFloat() / longest
        val width = (source.width * ratio).toInt().coerceAtLeast(1)
        val height = (source.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, width, height, true)
    }

    private fun applyOrientation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val degrees = readRotationDegrees(context, uri)
        if (degrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun readRotationDegrees(context: Context, uri: Uri): Int {
        return try {
            val orientation = context.contentResolver.openInputStream(uri)?.use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: return 0
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (e: IOException) {
            0
        }
    }
}