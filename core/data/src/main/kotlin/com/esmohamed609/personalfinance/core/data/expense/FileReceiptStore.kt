package com.esmohamed609.personalfinance.core.data.expense

import android.content.Context
import android.net.Uri
import com.esmohamed609.personalfinance.core.domain.expense.ReceiptStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Stores receipt images as private files under `files/receipts`, named by random id. Only `file:`
 * URIs inside that folder are ever returned or deleted.
 */
class FileReceiptStore(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ReceiptStore {

    private val appContext = context.applicationContext
    private val directory: File by lazy { File(appContext.filesDir, DIRECTORY).apply { mkdirs() } }

    override suspend fun import(sourceUri: String): String? = withContext(ioDispatcher) {
        val source = Uri.parse(sourceUri)
        val extension = appContext.contentResolver.getType(source)?.let(::extensionFor) ?: "jpg"
        val target = File(directory, "${UUID.randomUUID()}.$extension")
        try {
            val input = appContext.contentResolver.openInputStream(source) ?: return@withContext null
            input.use { stream ->
                target.outputStream().use { out ->
                    val copied = stream.copyTo(out)
                    if (copied == 0L || copied > MAX_BYTES) throw IOException("Unexpected receipt size: $copied")
                }
            }
            Uri.fromFile(target).toString()
        } catch (failure: IOException) {
            target.delete()
            null
        } catch (denied: SecurityException) {
            target.delete()
            null
        }
    }

    override suspend fun prune(keep: Set<String>): Int = withContext(ioDispatcher) {
        val files = directory.listFiles().orEmpty()
        files.count { file -> Uri.fromFile(file).toString() !in keep && file.delete() }
    }

    private fun extensionFor(mimeType: String): String = when (mimeType.lowercase()) {
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/heic", "image/heif" -> "heic"
        else -> "jpg"
    }

    companion object {
        const val DIRECTORY = "receipts"

        /** Receipts larger than this are refused, to keep the app's storage in check. */
        const val MAX_BYTES = 20L * 1024 * 1024
    }
}
