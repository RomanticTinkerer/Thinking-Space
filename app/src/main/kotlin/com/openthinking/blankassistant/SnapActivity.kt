package com.openthinking.blankassistant

import android.content.ActivityNotFoundException
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import com.openthinking.blankassistant.storage.CaptureStore
import java.io.File
import kotlin.concurrent.thread

/**
 * Snap: opens the camera app, saves the photo the same way a shared image is saved, and closes.
 * It has no screen of its own, only a toast.
 */
class SnapActivity : ComponentActivity() {

    // A fixed name, so the photo is still found if Android restarts the app while the camera is open.
    private val photo get() = File(cacheDir, "snap/photo.jpg")
    private val photoUri get() = FileProvider.getUriForFile(this, "$packageName.files", photo)

    private val camera = registerForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) {
            save()
        } else {
            photo.delete()
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return // the camera is already open, its result is on the way
        photo.parentFile?.mkdirs()
        try {
            camera.launch(photoUri)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.msg_no_camera, Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun save() {
        val uri = photoUri
        thread {
            val saved = CaptureStore.saveImage(this, uri) != null
            photo.delete()
            runOnUiThread {
                Toast.makeText(
                    this,
                    if (saved) getString(R.string.msg_shared_saved, 1) else getString(R.string.msg_shared_failed),
                    Toast.LENGTH_SHORT,
                ).show()
                finish()
            }
        }
    }
}
