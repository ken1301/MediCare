package com.example.medicare.rn

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.FileProvider
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.ActivityEventListener
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.bridge.WritableMap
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
  private var useGroupModel = false
  private val measureExecutor: ExecutorService = Executors.newSingleThreadExecutor()

  init {
    context.addActivityEventListener(this)
  }

  override fun getName(): String = MODULE_NAME

  @ReactMethod
  fun scan(source: String, promise: Promise) = startScan(source, false, promise)

  /** Reads with the project's own model first; ML Kit takes over if it cannot. */
  @ReactMethod
  fun scanWithGroupModel(source: String, promise: Promise) = startScan(source, true, promise)

  private fun startScan(source: String, groupModel: Boolean, promise: Promise) {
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
    useGroupModel = groupModel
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
    if (!useGroupModel) {
      recognizeWithMlKit(uri, imageUri, cameraFile, promise)
      return
    }
    measureExecutor.execute {
      val result = try {
        groupResult(uri, imageUri)
      } catch (error: Throwable) {
        // A missing model, an unsupported CPU or low memory must not stop a scan.
        Log.w(MODULE_NAME, "Group model unavailable: ${error.javaClass.simpleName}")
        null
      }
      context.runOnUiQueueThread {
        if (result == null) {
          recognizeWithMlKit(uri, imageUri, cameraFile, promise)
        } else {
          clearPending()
          promise.resolve(result)
        }
      }
    }
  }

  private fun groupResult(source: Uri, imageUri: Uri): WritableMap? {
    val started = SystemClock.elapsedRealtime()
    val page = uprightBitmap(source) ?: return null
    val lines = try {
      GroupOcrEngine(context).use { it.read(page) }
    } finally {
      page.recycle()
    }
    Log.i(MODULE_NAME, "Group model: ${lines.size} lines in ${SystemClock.elapsedRealtime() - started} ms")
    if (lines.isEmpty()) return null
    return scanResult(readingOrder(lines.map { it.placed }), lines.map { it.confidence }, source, imageUri)
  }

  /** The photo turned the way it was taken, with its long side at most PAGE_MAX_SIDE. */
  private fun uprightBitmap(uri: Uri): Bitmap? {
    val bitmap = decodeBitmap(uri, PAGE_MAX_SIDE) ?: return null
    val orientation = try {
      context.contentResolver.openInputStream(uri)?.use {
        ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
      }
    } catch (_: Exception) {
      null
    }
    val degrees = when (orientation) {
      ExifInterface.ORIENTATION_ROTATE_90 -> 90f
      ExifInterface.ORIENTATION_ROTATE_180 -> 180f
      ExifInterface.ORIENTATION_ROTATE_270 -> 270f
      else -> return bitmap
    }
    val turned = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true)
    if (turned !== bitmap) bitmap.recycle()
    return turned
  }

  private fun decodeBitmap(uri: Uri, maxSide: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
    val options = BitmapFactory.Options().apply {
      inSampleSize = sample
      inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
  }

  private fun recognizeWithMlKit(uri: Uri, imageUri: Uri, cameraFile: File?, promise: Promise) {
    try {
      val image = InputImage.fromFilePath(context, uri)
      val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
      pendingRecognizer = recognizer
      recognizer.process(image)
        .addOnSuccessListener { text ->
          measureExecutor.execute {
            try {
              val confidences = text.textBlocks.flatMap { it.lines }.map { it.confidence }
              promise.resolve(scanResult(pageText(text), confidences, uri, imageUri))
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

  /** One confidence per line; 0 means the engine gave none. */
  private fun scanResult(text: String, lineConfidences: List<Float>, source: Uri, imageUri: Uri) = Arguments.createMap().apply {
    putString("text", text)
    putString("imageUri", imageUri.toString())
    putInt("lineCount", lineConfidences.size)
    val confidences = lineConfidences.filter { it > 0f }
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
    val bitmap = decodeBitmap(uri, BLUR_MAX_SIDE)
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

  /** ML Kit's lines in page order; a line it gives no position goes last. */
  private fun pageText(text: Text): String {
    val (placed, unplaced) = text.textBlocks.flatMap { it.lines }.partition { it.cornerPoints?.size == 4 }
    if (placed.isEmpty()) return text.text
    val lines = placed.map { line ->
      PlacedLine(line.text, line.cornerPoints!!.flatMap { listOf(it.x.toFloat(), it.y.toFloat()) }.toFloatArray())
    }
    return (listOf(readingOrder(lines)) + unplaced.map { it.text }).joinToString("\n")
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
    private const val PAGE_MAX_SIDE = 4096
    private const val PHOTO_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000

    private object MediaStoreExtra {
      const val OUTPUT = "output"
    }
  }
}
