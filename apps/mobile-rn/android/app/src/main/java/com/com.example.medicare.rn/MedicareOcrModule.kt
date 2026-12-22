package com.example.medicare.rn

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.ActivityEventListener
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MedicareOcrModule(
  private val context: ReactApplicationContext,
) : ReactContextBaseJavaModule(context), ActivityEventListener {

  private var pendingPromise: Promise? = null
  private var pendingCameraUri: Uri? = null
  private var pendingCameraFile: File? = null
  private var pendingRecognizer: TextRecognizer? = null
  private val measureExecutor: ExecutorService = Executors.newSingleThreadExecutor()

  init {
    context.addActivityEventListener(this)
  }

  override fun getName(): String = MODULE_NAME

  @ReactMethod
  fun scan(source: String, promise: Promise) {
    val activity = context.currentActivity
    if (activity == null) {
      promise.reject("OCR_ACTIVITY_UNAVAILABLE", "Không thể mở camera khi ứng dụng chưa sẵn sàng.")
      return
    }
    if (pendingPromise != null) {
      promise.reject("OCR_IN_PROGRESS", "Một phiên OCR khác đang được xử lý.")
      return
    }

    val intent = when (source) {
      SOURCE_CAMERA -> {
        val uri = try {
          createCameraUri()
        } catch (error: Exception) {
          promise.reject("OCR_FILE_PREPARE_FAILED", "Không thể chuẩn bị tệp ảnh tạm cho OCR.", error)
          return
        }
        pendingCameraUri = uri
        Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).apply {
          putExtra(MediaStoreExtra.OUTPUT, uri)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
      }
      SOURCE_GALLERY -> Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
        type = "image/*"
        addCategory(Intent.CATEGORY_OPENABLE)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
      }
      else -> {
        promise.reject("OCR_SOURCE_INVALID", "Nguồn ảnh OCR không hợp lệ.")
        return
      }
    }

    pendingPromise = promise
    try {
      activity.startActivityForResult(intent, REQUEST_CODE)
    } catch (error: Exception) {
      clearPending()
      promise.reject("OCR_LAUNCH_FAILED", "Không thể mở nguồn ảnh OCR.", error)
    }
  }

  @ReactMethod
  fun pickDocument(promise: Promise) {
    val activity = context.currentActivity
    if (activity == null) {
      promise.reject("PICKER_ACTIVITY_UNAVAILABLE", "Không thể mở trình chọn tệp khi ứng dụng chưa sẵn sàng.")
      return
    }
    if (pendingPromise != null) {
      promise.reject("PICKER_IN_PROGRESS", "Một thao tác chọn tệp khác đang được xử lý.")
      return
    }

    pendingPromise = promise
    try {
      val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
        type = "image/*"
        addCategory(Intent.CATEGORY_OPENABLE)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      activity.startActivityForResult(intent, PICK_DOCUMENT_REQUEST_CODE)
    } catch (error: Exception) {
      clearPending()
      promise.reject("PICKER_LAUNCH_FAILED", "Không thể mở trình chọn chứng chỉ.", error)
    }
  }

  override fun onActivityResult(activity: Activity, requestCode: Int, resultCode: Int, data: Intent?) {
    if (requestCode != REQUEST_CODE && requestCode != PICK_DOCUMENT_REQUEST_CODE) return
    val promise = pendingPromise ?: return
    val uri = if (resultCode == Activity.RESULT_OK) {
      // The camera writes to the file we prepared; the gallery returns the picked image.
      if (requestCode == REQUEST_CODE) pendingCameraUri ?: data?.data else data?.data
    } else {
      null
    }
    if (uri == null) {
      clearPending()
      promise.resolve(null)
      return
    }
    if (requestCode == REQUEST_CODE && uri == data?.data) {
      // Keep reading a picked photo after a restart so the review screen can show it.
      try {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
      } catch (_: Exception) {
        // Not every provider grants persistable access; the preview then hides itself.
      }
    }
    if (requestCode == PICK_DOCUMENT_REQUEST_CODE) {
      val result = Arguments.createMap().apply {
        putString("uri", uri.toString())
        putString("name", resolveDisplayName(uri))
        putString("type", context.contentResolver.getType(uri) ?: "image/jpeg")
      }
      clearPending()
      promise.resolve(result)
      return
    }
    recognize(uri, promise)
  }

  override fun onNewIntent(intent: Intent) = Unit

  override fun invalidate() {
    pendingRecognizer?.close()
    pendingRecognizer = null
    clearPending()
    measureExecutor.shutdown()
    context.removeActivityEventListener(this)
    super.invalidate()
  }

  private fun recognize(uri: Uri, promise: Promise) {
    // The camera photo stays in cache/ocr so the review screen can show it.
    val cameraFile = pendingCameraFile
    pendingCameraFile = null
    val imageUri = cameraFile?.let { Uri.fromFile(it) } ?: uri
    try {
      val image = InputImage.fromFilePath(context, uri)
      val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
      pendingRecognizer = recognizer
      recognizer.process(image)
        .addOnSuccessListener { text ->
          measureExecutor.execute {
            try {
              promise.resolve(scanResult(text, uri, imageUri))
            } catch (error: Exception) {
              promise.reject("OCR_RECOGNITION_FAILED", "Không thể nhận dạng chữ trong ảnh.", error)
            }
          }
        }
        .addOnFailureListener { error ->
          cameraFile?.delete()
          promise.reject("OCR_RECOGNITION_FAILED", "Không thể nhận dạng chữ trong ảnh.", error)
        }
        .addOnCompleteListener {
          recognizer.close()
          if (pendingRecognizer === recognizer) pendingRecognizer = null
          clearPending()
        }
    } catch (error: Exception) {
      cameraFile?.delete()
      pendingRecognizer?.close()
      pendingRecognizer = null
      clearPending()
      promise.reject("OCR_IMAGE_INVALID", "Không thể đọc ảnh đã chọn.", error)
    }
  }

  private fun scanResult(text: Text, source: Uri, imageUri: Uri) = Arguments.createMap().apply {
    val lines = text.textBlocks.flatMap { it.lines }
    putString("text", readingOrder(text))
    putString("imageUri", imageUri.toString())
    putInt("lineCount", lines.size)
    val confidences = lines.map { it.confidence }.filter { it > 0f }
    if (confidences.isEmpty()) putNull("meanConfidence") else putDouble("meanConfidence", confidences.average())
    val blur = blurScore(source)
    if (blur == null) putNull("blurScore") else putDouble("blurScore", blur)
  }

  /**
   * Variance of the 4-neighbour Laplacian over luminance, on a copy whose long
   * side is at most 800 px. Sharp photos have strong edges, so a low variance
   * means blur. Runs on measureExecutor, never on the UI thread.
   */
  private fun blurScore(uri: Uri): Double? = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > BLUR_MAX_SIDE) sample *= 2
    val options = BitmapFactory.Options().apply {
      inSampleSize = sample
      inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    bitmap?.let { laplacianVariance(it).also { _ -> it.recycle() } }
  } catch (_: Exception) {
    null
  }

  private fun laplacianVariance(bitmap: Bitmap): Double? {
    val width = bitmap.width
    val height = bitmap.height
    if (width < 3 || height < 3) return null
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    val luma = DoubleArray(pixels.size) { index ->
      val color = pixels[index]
      0.299 * ((color shr 16) and 0xFF) + 0.587 * ((color shr 8) and 0xFF) + 0.114 * (color and 0xFF)
    }
    var sum = 0.0
    var sumSquares = 0.0
    var count = 0
    for (y in 1 until height - 1) {
      for (x in 1 until width - 1) {
        val i = y * width + x
        val value = 4 * luma[i] - luma[i - width] - luma[i + width] - luma[i - 1] - luma[i + 1]
        sum += value
        sumSquares += value * value
        count++
      }
    }
    val mean = sum / count
    return sumSquares / count - mean * mean
  }

  /**
   * ML Kit groups text into blocks, so a quantity column ("20 viên") or an
   * instruction can come out far from its medicine. Rebuild the page row by
   * row: lines whose centres sit at the same height join, left to right.
   */
  private fun readingOrder(text: Text): String {
    val lines = text.textBlocks.flatMap { it.lines }
    val placed = lines.filter { it.boundingBox != null }
    if (placed.isEmpty()) return text.text
    val rows = mutableListOf<MutableList<Text.Line>>()
    for (line in placed.sortedBy { it.boundingBox!!.centerY() }) {
      val box = line.boundingBox!!
      val row = rows.lastOrNull()
      val rowCentre = row?.map { it.boundingBox!!.centerY() }?.average()
      if (row != null && rowCentre != null && Math.abs(box.centerY() - rowCentre) < box.height() * 0.5) {
        row.add(line)
      } else {
        rows.add(mutableListOf(line))
      }
    }
    val ordered = rows.map { row ->
      row.sortedBy { it.boundingBox!!.left }.joinToString("  ") { it.text }
    }
    val unplaced = lines.filter { it.boundingBox == null }.map { it.text }
    return (ordered + unplaced).joinToString("\n")
  }

  private fun createCameraUri(): Uri {
    val directory = File(context.cacheDir, "ocr").apply { mkdirs() }
    // Photos are kept for the review screen; drop the ones nobody can still be reviewing.
    val cutoff = System.currentTimeMillis() - PHOTO_MAX_AGE_MS
    directory.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
    val file = File.createTempFile("prescription_", ".jpg", directory)
    pendingCameraFile = file
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
  }

  private fun resolveDisplayName(uri: Uri): String {
    context.contentResolver.query(
      uri,
      arrayOf(OpenableColumns.DISPLAY_NAME),
      null,
      null,
      null,
    )?.use { cursor ->
      val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
      if (index >= 0 && cursor.moveToFirst()) {
        cursor.getString(index)?.takeIf { it.isNotBlank() }?.let { return it }
      }
    }
    return "doctor-certificate.jpg"
  }

  private fun clearPending() {
    pendingPromise = null
    pendingCameraUri = null
    pendingCameraFile?.delete()
    pendingCameraFile = null
  }

  companion object {
    private const val MODULE_NAME = "MedicareOcrScanner"
    private const val REQUEST_CODE = 4307
    private const val PICK_DOCUMENT_REQUEST_CODE = 4308
    private const val SOURCE_CAMERA = "camera"
    private const val SOURCE_GALLERY = "gallery"
    private const val BLUR_MAX_SIDE = 800
    private const val PHOTO_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000

    private object MediaStoreExtra {
      const val OUTPUT = "output"
    }
  }
}
