package com.esmohamed609.personalfinance.core.designsystem.component

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private sealed interface LocalImageState {
    data object Loading : LocalImageState
    data object Failed : LocalImageState
    data class Ready(val bitmap: Bitmap) : LocalImageState
}

/**
 * Shows an image stored in the app's own files, given its `file:` URI. Decoding happens off the main
 * thread and is downsampled to about [maxDimensionPx], so large camera photos never exhaust memory.
 * A missing or unreadable file shows a warning icon instead of crashing.
 */
@Composable
fun FinanceLocalImage(
    fileUri: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    maxDimensionPx: Int = 1280,
) {
    val state by produceState<LocalImageState>(LocalImageState.Loading, fileUri, maxDimensionPx) {
        value = withContext(Dispatchers.IO) { decode(fileUri, maxDimensionPx) }
    }
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        when (val current = state) {
            LocalImageState.Loading -> CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            LocalImageState.Failed -> Icon(
                Icons.Filled.Warning,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            is LocalImageState.Ready -> Image(
                bitmap = current.bitmap.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

private fun decode(fileUri: String, maxDimension: Int): LocalImageState {
    val path = runCatching { Uri.parse(fileUri).path }.getOrNull() ?: return LocalImageState.Failed
    val file = File(path)
    if (!file.isFile) return LocalImageState.Failed
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return LocalImageState.Failed
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxDimension || bounds.outHeight / (sample * 2) >= maxDimension) {
        sample *= 2
    }
    val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    return if (bitmap != null) LocalImageState.Ready(bitmap) else LocalImageState.Failed
}
