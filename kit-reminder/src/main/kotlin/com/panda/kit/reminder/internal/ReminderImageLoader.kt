package com.panda.kit.reminder.internal

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.panda.kit.core.PandaKitLog
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal object ReminderImageLoader {
    internal const val DEFAULT_HERO_MAX_DIMENSION_PX: Int = 1080
    internal const val DEFAULT_BACKGROUND_MAX_DIMENSION_PX: Int = 1440

    private const val LOG_TAG: String = "ReminderImageLoader"
    private const val MEMORY_CACHE_MAX_KB: Int = 4 * 1024
    private const val BYTES_PER_KILOBYTE: Int = 1024
    private const val DISK_CACHE_DIR_NAME: String = "pandakit_reminder_images"
    private const val DISK_CACHE_MAX_BYTES: Long = 5L * 1024L * 1024L
    private const val DISK_CACHE_MAX_FILES: Int = 24
    private const val CONNECT_TIMEOUT_MS: Int = 8_000
    private const val READ_TIMEOUT_MS: Int = 8_000
    private const val MAX_DOWNLOAD_BYTES: Int = 5 * 1024 * 1024
    private const val IO_BUFFER_SIZE_BYTES: Int = 8 * 1024
    private const val MAX_REDIRECT_COUNT: Int = 3
    private const val HTTP_OK_MIN: Int = 200
    private const val HTTP_OK_MAX: Int = 299
    private const val HTTP_REDIRECT_MIN: Int = 300
    private const val HTTP_REDIRECT_MAX: Int = 399
    private const val MIN_DIMENSION_PX: Int = 64
    private const val HEX_RADIX_MASK: Int = 0xFF
    private const val HEX_RADIX: Int = 16

    private val memoryCacheLock: Any = Any()

    private val memoryCache: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(MEMORY_CACHE_MAX_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / BYTES_PER_KILOBYTE).coerceAtLeast(1)
        }
    }

    internal suspend fun loadBitmap(
        context: Context,
        url: String,
        maxDimensionPx: Int = DEFAULT_HERO_MAX_DIMENSION_PX,
    ): Bitmap? {
        val normalizedUrl = url.trim()
        if (!isSupportedHttpUrl(normalizedUrl)) {
            return null
        }

        val safeMaxDimensionPx = maxDimensionPx.coerceAtLeast(MIN_DIMENSION_PX)
        val memoryKey = "$normalizedUrl#$safeMaxDimensionPx"
        getFromMemoryCache(memoryKey)?.let { cachedBitmap ->
            return cachedBitmap
        }

        val applicationContext = context.applicationContext
        return withContext(Dispatchers.IO) {
            try {
                coroutineContext.ensureActive()
                val cacheDirectory = File(applicationContext.cacheDir, DISK_CACHE_DIR_NAME)
                if (!cacheDirectory.exists()) {
                    cacheDirectory.mkdirs()
                }

                val hashedFileName = sha256Hex(normalizedUrl)
                val cachedFile = File(cacheDirectory, hashedFileName)

                if (cachedFile.exists() && cachedFile.length() > 0L) {
                    val diskBitmap = decodeDownsampledBitmap(
                        imageFile = cachedFile,
                        maxDimensionPx = safeMaxDimensionPx,
                    )
                    if (diskBitmap != null) {
                        cachedFile.setLastModified(System.currentTimeMillis())
                        putInMemoryCache(memoryKey, diskBitmap)
                        return@withContext diskBitmap
                    } else {
                        cachedFile.delete()
                    }
                }

                coroutineContext.ensureActive()
                val isDownloaded = downloadToDiskCacheAtomically(
                    sourceUrl = normalizedUrl,
                    cacheDirectory = cacheDirectory,
                    destinationFile = cachedFile,
                )
                if (!isDownloaded) {
                    return@withContext null
                }

                pruneDiskCacheIfNeeded(cacheDirectory)

                val decodedBitmap = decodeDownsampledBitmap(
                    imageFile = cachedFile,
                    maxDimensionPx = safeMaxDimensionPx,
                )
                if (decodedBitmap != null) {
                    putInMemoryCache(memoryKey, decodedBitmap)
                } else {
                    cachedFile.delete()
                }
                decodedBitmap
            } catch (outOfMemoryError: OutOfMemoryError) {
                clearMemoryCache()
                PandaKitLog.warn(LOG_TAG, "OutOfMemoryError while decoding reminder image", outOfMemoryError)
                null
            } catch (ioException: IOException) {
                PandaKitLog.warn(LOG_TAG, "Network or disk I/O failure loading reminder image", ioException)
                null
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.warn(LOG_TAG, "Unexpected error loading reminder image", throwable)
                null
            }
        }
    }

    internal fun calculateInSampleSize(
        rawWidth: Int,
        rawHeight: Int,
        maxDimensionPx: Int,
    ): Int {
        val safeMaxDimensionPx = maxDimensionPx.coerceAtLeast(MIN_DIMENSION_PX)
        var sampleSize = 1
        if (rawHeight > safeMaxDimensionPx || rawWidth > safeMaxDimensionPx) {
            var halfHeight = rawHeight / 2
            var halfWidth = rawWidth / 2
            while (
                halfHeight / sampleSize >= safeMaxDimensionPx ||
                halfWidth / sampleSize >= safeMaxDimensionPx
            ) {
                sampleSize *= 2
                if (sampleSize <= 0) {
                    return 1
                }
            }
            if (rawHeight / sampleSize > safeMaxDimensionPx || rawWidth / sampleSize > safeMaxDimensionPx) {
                sampleSize *= 2
            }
        }
        return sampleSize.coerceAtLeast(1)
    }

    private fun isSupportedHttpUrl(candidateUrl: String): Boolean {
        if (candidateUrl.isBlank()) return false
        return candidateUrl.startsWith("https://", ignoreCase = true) ||
            candidateUrl.startsWith("http://", ignoreCase = true)
    }

    private fun getFromMemoryCache(memoryKey: String): Bitmap? {
        synchronized(memoryCacheLock) {
            val cachedBitmap = memoryCache.get(memoryKey) ?: return null
            if (cachedBitmap.isRecycled) {
                memoryCache.remove(memoryKey)
                return null
            }
            return cachedBitmap
        }
    }

    private fun putInMemoryCache(memoryKey: String, bitmap: Bitmap) {
        if (bitmap.isRecycled) return
        synchronized(memoryCacheLock) {
            memoryCache.put(memoryKey, bitmap)
        }
    }

    private fun clearMemoryCache() {
        synchronized(memoryCacheLock) {
            memoryCache.evictAll()
        }
    }

    private suspend fun downloadToDiskCacheAtomically(
        sourceUrl: String,
        cacheDirectory: File,
        destinationFile: File,
    ): Boolean {
        val temporaryFile = File(cacheDirectory, "${destinationFile.name}.${System.nanoTime()}.tmp")
        var activeConnection: HttpURLConnection? = null
        try {
            var currentUrl = sourceUrl
            var redirectCount = 0
            while (redirectCount <= MAX_REDIRECT_COUNT) {
                coroutineContext.ensureActive()
                val connection = (URL(currentUrl).openConnection() as? HttpURLConnection)
                    ?: return false
                activeConnection = connection
                connection.connectTimeout = CONNECT_TIMEOUT_MS
                connection.readTimeout = READ_TIMEOUT_MS
                connection.useCaches = false
                connection.instanceFollowRedirects = true
                connection.requestMethod = "GET"
                connection.connect()

                val responseCode = connection.responseCode
                if (responseCode in HTTP_REDIRECT_MIN..HTTP_REDIRECT_MAX) {
                    val redirectLocation = connection.getHeaderField("Location")
                    connection.disconnect()
                    activeConnection = null
                    if (redirectLocation.isNullOrBlank()) {
                        return false
                    }
                    val resolvedRedirectUrl = URL(URL(currentUrl), redirectLocation).toString()
                    if (!isSupportedHttpUrl(resolvedRedirectUrl)) {
                        return false
                    }
                    currentUrl = resolvedRedirectUrl
                    redirectCount += 1
                    continue
                }

                if (responseCode !in HTTP_OK_MIN..HTTP_OK_MAX) {
                    return false
                }

                val declaredLength = connection.contentLengthLong
                if (declaredLength > MAX_DOWNLOAD_BYTES.toLong()) {
                    PandaKitLog.warn(LOG_TAG, "Image payload exceeds 5 MB cap ($declaredLength bytes)")
                    return false
                }

                connection.inputStream.use { inputStream ->
                    FileOutputStream(temporaryFile).use { fileOutputStream ->
                        val buffer = ByteArray(IO_BUFFER_SIZE_BYTES)
                        var totalBytesRead = 0
                        while (true) {
                            coroutineContext.ensureActive()
                            val bytesRead = inputStream.read(buffer)
                            if (bytesRead < 0) {
                                break
                            }
                            totalBytesRead += bytesRead
                            if (totalBytesRead > MAX_DOWNLOAD_BYTES) {
                                PandaKitLog.warn(LOG_TAG, "Aborted image download exceeding 5 MB cap")
                                return false
                            }
                            fileOutputStream.write(buffer, 0, bytesRead)
                        }
                        fileOutputStream.fd.sync()
                    }
                }

                if (temporaryFile.length() <= 0L) {
                    return false
                }

                if (destinationFile.exists()) {
                    destinationFile.delete()
                }
                val didRename = temporaryFile.renameTo(destinationFile)
                if (!didRename) {
                    temporaryFile.copyTo(target = destinationFile, overwrite = true)
                    temporaryFile.delete()
                }
                return destinationFile.exists() && destinationFile.length() > 0L
            }
            return false
        } finally {
            activeConnection?.disconnect()
            if (temporaryFile.exists()) {
                temporaryFile.delete()
            }
        }
    }

    private fun decodeDownsampledBitmap(
        imageFile: File,
        maxDimensionPx: Int,
    ): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(imageFile.absolutePath, boundsOptions)
        val rawWidth = boundsOptions.outWidth
        val rawHeight = boundsOptions.outHeight
        if (rawWidth <= 0 || rawHeight <= 0) {
            return null
        }

        val initialSampleSize = calculateInSampleSize(
            rawWidth = rawWidth,
            rawHeight = rawHeight,
            maxDimensionPx = maxDimensionPx,
        )
        return try {
            val decodeOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = false
                inSampleSize = initialSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(imageFile.absolutePath, decodeOptions)
        } catch (_: OutOfMemoryError) {
            clearMemoryCache()
            val fallbackOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = false
                inSampleSize = (initialSampleSize * 2).coerceAtLeast(2)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(imageFile.absolutePath, fallbackOptions)
        }
    }

    private fun pruneDiskCacheIfNeeded(cacheDirectory: File) {
        val files = cacheDirectory.listFiles()?.filter { candidateFile ->
            candidateFile.isFile && !candidateFile.name.endsWith(".tmp")
        } ?: return

        var totalBytes = files.sumOf { candidateFile -> candidateFile.length() }
        if (files.size <= DISK_CACHE_MAX_FILES && totalBytes <= DISK_CACHE_MAX_BYTES) {
            return
        }

        val oldestFirstFiles = files.sortedBy { candidateFile -> candidateFile.lastModified() }
        var remainingCount = oldestFirstFiles.size
        for (candidateFile in oldestFirstFiles) {
            if (remainingCount <= DISK_CACHE_MAX_FILES && totalBytes <= DISK_CACHE_MAX_BYTES) {
                break
            }
            val fileBytes = candidateFile.length()
            if (candidateFile.delete()) {
                totalBytes = (totalBytes - fileBytes).coerceAtLeast(0L)
                remainingCount -= 1
            }
        }
    }

    private fun sha256Hex(rawInput: String): String {
        val digestBytes = MessageDigest.getInstance("SHA-256")
            .digest(rawInput.toByteArray(Charsets.UTF_8))
        val hexBuilder = StringBuilder(digestBytes.size * 2)
        for (byteValue in digestBytes) {
            val unsignedValue = byteValue.toInt() and HEX_RADIX_MASK
            if (unsignedValue < HEX_RADIX) {
                hexBuilder.append('0')
            }
            hexBuilder.append(unsignedValue.toString(HEX_RADIX))
        }
        return hexBuilder.toString()
    }
}
