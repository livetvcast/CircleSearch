package com.circlesearch

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Path
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

/**
 * Shows the captured screenshot, lets the user select an area, crops ONLY
 * that area and hands it to Google Lens (or the share sheet).
 *
 * The full screenshot file is deleted as soon as we leave this screen.
 */
class CropActivity : Activity() {

    private var fullFile: File? = null
    private var fullBitmap: Bitmap? = null
    private lateinit var cropView: CropView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_crop)

        val path = intent.getStringExtra(EXTRA_IMAGE_PATH)
        if (path == null) {
            finish()
            return
        }
        fullFile = File(path)
        fullBitmap = BitmapFactory.decodeFile(path)
        val bitmap = fullBitmap
        if (bitmap == null) {
            Toast.makeText(this, "Could not load screenshot", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        cropView = findViewById(R.id.crop_view)
        cropView.setBitmap(bitmap)

        val btnMode = findViewById<Button>(R.id.btn_mode)
        btnMode.setOnClickListener {
            cropView.circleMode = !cropView.circleMode
            btnMode.text = if (cropView.circleMode) "Mode: Circle" else "Mode: Rectangle"
        }
        findViewById<Button>(R.id.btn_cancel).setOnClickListener { finish() }
        findViewById<Button>(R.id.btn_search).setOnClickListener { onSearchClicked() }
    }

    private fun onSearchClicked() {
        val src = fullBitmap ?: return
        val sel = cropView.getSelection()
        if (sel == null || sel.width() < 10 || sel.height() < 10) {
            Toast.makeText(
                this,
                "Drag on the image to select an area first",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val cropped: Bitmap = if (cropView.circleMode) {
            // Circle mode: crop the square around the circle and mask the
            // corners transparent, so Lens receives a circular image.
            val side = min(sel.width(), sel.height()).toInt()
            val left = (sel.centerX() - side / 2f).toInt().coerceIn(0, src.width - side)
            val top = (sel.centerY() - side / 2f).toInt().coerceIn(0, src.height - side)
            val square = Bitmap.createBitmap(src, left, top, side, side)
            circleMask(square)
        } else {
            Bitmap.createBitmap(
                src,
                sel.left.toInt(),
                sel.top.toInt(),
                sel.width().toInt(),
                sel.height().toInt()
            )
        }

        val cropFile = TempStore.newFile(this, "crop")
        FileOutputStream(cropFile).use { out ->
            cropped.compress(Bitmap.CompressFormat.PNG, 100, out)
        }

        LensLauncher.openLensOrShare(this, cropFile)

        // Delete the FULL screenshot immediately.
        TempStore.delete(fullFile)
        // The small crop is deleted after Lens/Share had time to read it;
        // anything left is removed by TempStore.cleanup() on next app start.
        Handler(Looper.getMainLooper()).postDelayed(
            { TempStore.delete(cropFile) },
            CROP_DELETE_DELAY_MS
        )
        finish()
    }

    private fun circleMask(square: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(square.width, square.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val path = Path().apply {
            addCircle(
                square.width / 2f,
                square.height / 2f,
                square.width / 2f,
                Path.Direction.CW
            )
        }
        canvas.clipPath(path)
        canvas.drawBitmap(square, 0f, 0f, null)
        return out
    }

    override fun onDestroy() {
        super.onDestroy()
        // If the user cancelled, the full screenshot is removed here too.
        TempStore.delete(fullFile)
        fullBitmap?.recycle()
        fullBitmap = null
    }

    companion object {
        const val EXTRA_IMAGE_PATH = "image_path"
        private const val CROP_DELETE_DELAY_MS = 120_000L
    }
}
