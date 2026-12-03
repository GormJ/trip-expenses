package com.lifetools.tripexpenses

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
internal fun ReceiptEditor(
    files: ReceiptFiles,
    receiptId: String?,
    busy: Boolean,
    loading: Boolean,
    onLoading: (Boolean) -> Unit,
    onChange: (String?) -> Unit,
    beforePicker: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var pendingCameraId by rememberSaveable { mutableStateOf<String?>(null) }
    var preview by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    fun receivePhoto(action: () -> String?) {
        onLoading(true)
        error = null
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { runCatching { action() } }
                result.onSuccess { if (it != null) onChange(it) }
                    .onFailure { error = "Couldn’t attach this photo. Try a different image under 24 MB." }
            } finally {
                onLoading(false)
            }
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { accepted ->
        pendingCameraId?.let { id -> receivePhoto { files.finishCamera(id, accepted) } }
        pendingCameraId = null
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) receivePhoto { files.importPhoto(uri) }
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LedgerGlyph(R.drawable.ic_receipt, 20.dp)
                Text("Receipt photo (optional)", style = MaterialTheme.typography.titleSmall)
            }
            if (receiptId != null) {
                ReceiptImage(files, receiptId, 320, Modifier.fillMaxWidth().height(125.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { preview = true }, enabled = !busy && !loading) { Text("View photo") }
                    TextButton(onClick = { onChange(null); error = null }, enabled = !busy && !loading) { Text("Remove photo") }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = {
                    beforePicker()
                    error = null
                    val id = UUID.randomUUID().toString()
                    pendingCameraId = id
                    try {
                        camera.launch(files.cameraUri(id))
                    } catch (_: RuntimeException) {
                        pendingCameraId = null
                        error = "Couldn’t open the camera. Choose a photo from the gallery."
                    }
                }, enabled = !busy && !loading) { Text("Take photo") }
                OutlinedButton(onClick = {
                    beforePicker()
                    error = null
                    try {
                        gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    } catch (_: RuntimeException) {
                        error = "Couldn’t open the photo picker."
                    }
                }, enabled = !busy && !loading) { Text("Choose photo") }
            }
            if (loading) Text("Attaching photo…", style = MaterialTheme.typography.bodySmall)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }
    if (preview && receiptId != null) {
        AlertDialog(
            onDismissRequest = { preview = false },
            title = { DialogHeading("Receipt photo", R.drawable.ic_receipt) },
            text = { ReceiptImage(files, receiptId, 1400, Modifier.fillMaxWidth().height(400.dp)) },
            confirmButton = { TextButton(onClick = { preview = false }) { Text("Done") } },
        )
    }
}

@Composable
private fun ReceiptImage(files: ReceiptFiles, id: String, maxEdge: Int, modifier: Modifier) {
    val bitmap by produceState<Result<Bitmap?>?>(null, id, maxEdge) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { files.preview(id, maxEdge) } }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        val photo = bitmap?.getOrNull()
        when {
            photo != null -> Image(photo.asImageBitmap(), "Receipt photo", Modifier.matchParentSize())
            bitmap == null -> CircularProgressIndicator()
            else -> Text("Photo unavailable")
        }
    }
}
