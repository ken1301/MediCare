package com.example.medicare.rn

import android.app.Activity
import android.content.Intent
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

class MedicareOcrModule(
  private val context: ReactApplicationContext,
) : ReactContextBaseJavaModule(context), ActivityEventListener {

  private var pendingPromise: Promise? = null
  private var pendingCameraUri: Uri? = null
  private var pendingCameraFile: File? = null
  private var pendingRecognizer: TextRecognizer? = null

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
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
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
    context.removeActivityEventListener(this)
    super.invalidate()
  }

  private fun recognize(uri: Uri, promise: Promise) {
    try {
      val image = InputImage.fromFilePath(context, uri)
      val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
      pendingRecognizer = recognizer
      recognizer.process(image)
        .addOnSuccessListener { text -> promise.resolve(readingOrder(text)) }
        .addOnFailureListener { error -> promise.reject("OCR_RECOGNITION_FAILED", "Không thể nhận dạng chữ trong ảnh.", error) }
        .addOnCompleteListener {
          recognizer.close()
          if (pendingRecognizer === recognizer) pendingRecognizer = null
          clearPending()
        }
    } catch (error: Exception) {
      pendingRecognizer?.close()
      pendingRecognizer = null
      clearPending()
      promise.reject("OCR_IMAGE_INVALID", "Không thể đọc ảnh đã chọn.", error)
    }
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

    private object MediaStoreExtra {
      const val OUTPUT = "output"
    }
  }
}
