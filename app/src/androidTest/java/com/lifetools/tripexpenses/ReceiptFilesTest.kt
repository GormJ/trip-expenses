package com.lifetools.tripexpenses

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.FileNotFoundException
import java.util.UUID

class ReceiptFilesTest {
    @Test fun cameraAndGalleryCopiesOutliveThePickerAndCanceledCapturesAreDiscarded() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val files = ReceiptFiles(context)
        val capture = UUID.randomUUID().toString()
        val uri = files.cameraUri(capture)
        val sample = Bitmap.createBitmap(64, 96, Bitmap.Config.ARGB_8888)
        context.contentResolver.openOutputStream(uri)!!.use {
            check(sample.compress(Bitmap.CompressFormat.JPEG, 90, it))
        }
        sample.recycle()
        val imported = files.importPhoto(uri)
        try {
            assertNull(files.finishCamera(capture, false))
            org.junit.Assert.assertThrows(FileNotFoundException::class.java) {
                context.contentResolver.openInputStream(uri)
            }
            files.publish(imported)
            files.discardDraft(imported)
            assertNotNull(files.preview(imported, 64)?.also { it.recycle() })
        } finally {
            files.discardDraft(imported)
            files.removeSaved(imported)
        }
    }
}
