package com.vibe.photomemo.media

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.location.Geocoder
import android.location.LocationManager
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.vibe.photomemo.data.Entry
import com.vibe.photomemo.data.MemoData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

object PhotoStore {

    fun dir(context: Context): File = File(context.filesDir, "photos").apply { mkdirs() }

    fun thumbDir(context: Context): File = File(context.filesDir, "thumbs").apply { mkdirs() }

    fun shareDir(context: Context): File = File(context.cacheDir, "share").apply { mkdirs() }

    fun photoFile(context: Context, entry: Entry): File = File(File(context.filesDir, "photos"), entry.photo)

    /** 읽기 전용 경로. mkdirs()를 부르지 않아 목록 그리기에서 디스크 접근을 피한다. */
    fun thumbFile(context: Context, entry: Entry): File =
        entry.thumb?.let { File(File(context.filesDir, "thumbs"), it) } ?: photoFile(context, entry)

    /** 사진을 찍을 빈 파일과 FileProvider URI를 만든다. */
    fun newTarget(context: Context): Pair<String, Uri> {
        val name = "${UUID.randomUUID()}.jpg"
        val file = File(dir(context), name)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return name to uri
    }

    fun deleteFiles(context: Context, entry: Entry) {
        photoFile(context, entry).delete()
        thumbFile(context, entry).delete()
    }

    /** 앱 시작 시 기록에 없는 사진(중단된 촬영 등)을 정리한다. */
    fun cleanup(context: Context, data: MemoData) {
        val keep = data.entries.map { it.photo }.toSet() + data.entries.mapNotNull { it.thumb }
        // 촬영 직후 앱이 종료된 경우 결과를 받기도 전에 지우지 않도록 최근 파일은 남긴다.
        val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        dir(context).listFiles()?.forEach {
            if (it.name !in keep && it.lastModified() < cutoff) it.delete()
        }
        thumbDir(context).listFiles()?.forEach {
            if (it.name !in keep && it.lastModified() < cutoff) it.delete()
        }
        // 공유할 때 만든 캐시 사본은 하루 지나면 지운다.
        File(context.cacheDir, "share").listFiles()?.forEach {
            if (it.lastModified() < cutoff) it.delete()
        }
    }

    data class PhotoInfo(val takenAt: Long?, val lat: Double?, val lng: Double?)

    fun readInfo(file: File): PhotoInfo {
        val exif = runCatching { ExifInterface(file) }.getOrNull()
            ?: return PhotoInfo(null, null, null)
        val raw = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
            ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
        val taken = raw?.let {
            runCatching { SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(it)?.time }.getOrNull()
        }
        val latLong = exif.latLong
        return PhotoInfo(taken, latLong?.getOrNull(0), latLong?.getOrNull(1))
    }

    /** 목록용 썸네일을 만들고 파일명을 돌려준다. 실패하면 null. */
    suspend fun makeThumb(context: Context, entry: Entry): String? = withContext(Dispatchers.IO) {
        val src = photoFile(context, entry)
        if (!src.exists()) return@withContext null
        val dst = File(thumbDir(context), "${entry.id}.jpg")
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(src.path, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 512) sample *= 2
            val decoded = BitmapFactory.decodeFile(
                src.path,
                BitmapFactory.Options().apply { inSampleSize = sample },
            ) ?: return@runCatching
            try {
                val orientation = runCatching {
                    ExifInterface(src).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                val rotation = when (orientation) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
                val upright = if (rotation == 0f) {
                    decoded
                } else {
                    Bitmap.createBitmap(
                        decoded, 0, 0, decoded.width, decoded.height,
                        Matrix().apply { postRotate(rotation) }, true,
                    )
                }
                try {
                    dst.outputStream().use { upright.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                } finally {
                    if (upright !== decoded) upright.recycle()
                }
            } finally {
                decoded.recycle()
            }
        }.onFailure { dst.delete() }
        if (dst.exists()) dst.name else null
    }

    /** 갤러리에서 고른 사진을 회전·배율을 적용해 JPEG로 저장한다. */
    fun writeTransformed(context: Context, uri: Uri, target: File, rotateDegrees: Float, scale: Float) {
        // 큰 사진은 표시할 때 필요한 크기로 줄여 디코드해 OOM을 피한다.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        // 긴 변이 3072px을 넘지 않게 줄여 디코드한다(회전 복사본까지 고려한 OOM 방지).
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (maxDim / sample > 3072) sample *= 2
        val bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("사진을 열 수 없습니다")
        try {
            // EXIF 회전 정보를 먼저 적용해 세로 사진이 눕지 않게 한다.
            val orientation = context.contentResolver.openInputStream(uri)?.use {
                runCatching {
                    ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            }
            val exifRotate = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            val cx = bitmap.width / 2f
            val cy = bitmap.height / 2f
            val matrix = Matrix().apply {
                postRotate(exifRotate)
                postRotate(rotateDegrees, cx, cy)
                postScale(scale, scale, cx, cy)
            }
            val out = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            try {
                target.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            } finally {
                if (out !== bitmap) out.recycle()
            }
        } finally {
            bitmap.recycle()
        }
    }

    /** 갤러리에서 가져온 파일의 확장자 결정. */
    fun extensionFor(mime: String?): String = when (mime?.lowercase()) {
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/heic", "image/heif" -> "heic"
        else -> "jpg"
    }

    fun mimeOf(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        "heic" -> "image/heic"
        else -> "image/jpeg"
    }

    fun hasLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

    fun hasCameraPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED

    /** 앱 카메라로 찍은 사진에 촬영 시각·위치를 EXIF로 기록한다. */
    fun writeCaptureTags(file: File, takenAt: Long, location: Pair<Double, Double>?) {
        runCatching {
            val exif = ExifInterface(file)
            val text = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date(takenAt))
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, text)
            exif.setAttribute(ExifInterface.TAG_DATETIME, text)
            location?.let { exif.setLatLong(it.first, it.second) }
            exif.saveAttributes()
        }
    }

    /** 사진 EXIF에 위치가 없을 때 마지막으로 알려진 위치를 사용한다. */
    fun lastLocation(context: Context): Pair<Double, Double>? {
        if (!hasLocationPermission(context)) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        for (provider in providers) {
            val location = runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
            if (location != null) return location.latitude to location.longitude
        }
        return null
    }

    suspend fun place(context: Context, lat: Double, lng: Double): String = withContext(Dispatchers.IO) {
        val key = placeKey(lat, lng)
        synchronized(places) { places[key] }?.let { return@withContext it }
        val fallback = String.format(Locale.US, "%.5f, %.5f", lat, lng)
        val answer = if (!Geocoder.isPresent()) {
            fallback
        } else {
            val address = runCatching {
                @Suppress("DEPRECATION")
                Geocoder(context, Locale.KOREAN).getFromLocation(lat, lng, 1)?.firstOrNull()
            }.getOrNull()
            address?.let {
                listOfNotNull(
                    it.countryName,
                    it.adminArea,
                    it.locality,
                    it.subLocality,
                    it.thoroughfare,
                ).distinct().joinToString(" ").ifBlank { fallback }
            } ?: fallback
        }
        synchronized(places) { places[key] = answer }
        answer
    }

    /** 같은 자리에서 찍은 사진(약 100m 이내)의 주소를 다시 조회하지 않도록 캐시한다. */
    private val places = object : LinkedHashMap<String, String>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>) = size > 200
    }

    private fun placeKey(lat: Double, lng: Double): String =
        String.format(Locale.US, "%.3f,%.3f", lat, lng)

    private val gpsTags = listOf(
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD,
    )

    /** 공유용 사본을 만들어 GPS 정보를 지우고 URI를 돌려준다. */
    fun shareUri(context: Context, entry: Entry): Uri? {
        val src = photoFile(context, entry)
        if (!src.exists()) return null
        val dst = File(shareDir(context), src.name)
        src.copyTo(dst, overwrite = true)
        runCatching {
            ExifInterface(dst).apply {
                gpsTags.forEach { tag -> runCatching { setAttribute(tag, null) } }
                saveAttributes()
            }
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dst)
    }
}
