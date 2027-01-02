package com.example.medicare.rn

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtLoggingLevel
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import java.io.Closeable
import java.nio.FloatBuffer
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The project's own prescription reader, fully on the device: a text detector
 * finds the lines, each line is straightened, then our recognizer reads it.
 * Not thread safe; create, use and close it on one background thread.
 */
class GroupOcrEngine(context: Context) : Closeable {

  class Line(val placed: PlacedLine, val confidence: Float)

  private val environment = OrtEnvironment.getEnvironment()
  private val detector: OrtSession
  private val recognizer: OrtSession
  private val characters: List<String>

  init {
    fun bytes(name: String) = context.assets.open(name).use { it.readBytes() }
    val dictionary = String(bytes(DICTIONARY), Charsets.UTF_8).split("\n").map { it.trimEnd('\r') }.toMutableList()
    if (dictionary.last().isEmpty()) dictionary.removeAt(dictionary.size - 1)
    characters = listOf("") + dictionary + " "
    val options = OrtSession.SessionOptions().apply {
      setIntraOpNumThreads(min(MAX_THREADS, Runtime.getRuntime().availableProcessors()))
      setSessionLogLevel(OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR)
    }
    options.use {
      detector = environment.createSession(bytes(DETECTOR), it)
      recognizer = try {
        environment.createSession(bytes(RECOGNIZER), it)
      } catch (error: Exception) {
        detector.close()
        throw error
      }
    }
  }

  fun read(page: Bitmap): List<Line> {
    // Halved copies keep small text smooth when a large photo is scaled down.
    val levels = mutableListOf(page)
    fun level(scale: Float): Bitmap {
      var index = 0
      while (scale * (1 shl (index + 1)) <= 1f) index++
      while (levels.size <= index) {
        val last = levels.last()
        levels.add(Bitmap.createScaledBitmap(last, max(1, last.width / 2), max(1, last.height / 2), true))
      }
      return levels[index]
    }
    try {
      return findLines(page, ::level).mapNotNull { corners ->
        val line = readLine(corners, page, ::level)
        if (line.text.isBlank()) null else Line(PlacedLine(line.text, corners), line.confidence)
      }
    } finally {
      levels.drop(1).forEach { it.recycle() }
    }
  }

  private fun findLines(page: Bitmap, level: (Float) -> Bitmap): List<FloatArray> {
    val scale = min(1f, DETECTOR_MAX_SIDE / max(page.width, page.height).toFloat())
    fun side(value: Int) = max(32, (value * scale / 32).roundToInt() * 32)
    val width = side(page.width)
    val height = side(page.height)
    val input = Bitmap.createScaledBitmap(level(scale), width, height, true)
    val data = channels(input, width, DETECTOR_MEAN, DETECTOR_DEVIATION)
    if (input !== page) input.recycle()
    val map = run(detector, data, height, width) { value ->
      @Suppress("UNCHECKED_CAST")
      val rows = (value as Array<Array<Array<FloatArray>>>)[0][0]
      FloatArray(width * height).also { all -> rows.forEachIndexed { y, row -> row.copyInto(all, y * width) } }
    }
    return findTextBoxes(map, width, height).map { box ->
      FloatArray(8) { i ->
        val size = if (i % 2 == 0) page.width else page.height
        val mapSize = if (i % 2 == 0) width else height
        (box[i] * size / mapSize).roundToInt().coerceIn(0, size).toFloat()
      }
    }
  }

  private fun readLine(corners: FloatArray, page: Bitmap, level: (Float) -> Bitmap): DecodedLine {
    fun distance(a: Int, b: Int) = hypot(corners[2 * a] - corners[2 * b], corners[2 * a + 1] - corners[2 * b + 1])
    val lineWidth = max(1f, max(distance(0, 1), distance(3, 2)))
    val lineHeight = max(1f, max(distance(0, 3), distance(1, 2)))
    val width = ceil(LINE_HEIGHT * lineWidth / lineHeight).toInt().coerceIn(8, LINE_MAX_WIDTH)
    val source = level(LINE_HEIGHT / lineHeight)
    val from = FloatArray(8) { corners[it] * (if (it % 2 == 0) source.width / page.width.toFloat() else source.height / page.height.toFloat()) }
    val w = width.toFloat()
    val h = LINE_HEIGHT.toFloat()
    val matrix = Matrix()
    if (!matrix.setPolyToPoly(from, 0, floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h), 0, 4)) return DecodedLine("", 0f)
    val line = Bitmap.createBitmap(width, LINE_HEIGHT, Bitmap.Config.ARGB_8888)
    Canvas(line).apply {
      drawColor(Color.WHITE)
      drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
    }
    // Trained with zero padding up to a multiple of 32, at least 320 wide.
    val padded = max(LINE_MIN_WIDTH, (width + 31) / 32 * 32)
    val data = channels(line, padded, LINE_MEAN, LINE_DEVIATION)
    line.recycle()
    return run(recognizer, data, LINE_HEIGHT, padded) { value ->
      @Suppress("UNCHECKED_CAST")
      decodeLine((value as Array<Array<FloatArray>>)[0], characters)
    }
  }

  private fun <T> run(session: OrtSession, data: FloatArray, height: Int, width: Int, use: (Any) -> T): T =
    OnnxTensor.createTensor(environment, FloatBuffer.wrap(data), longArrayOf(1, 3, height.toLong(), width.toLong())).use { input ->
      session.run(mapOf(session.inputNames.first() to input)).use { use(it[0].value) }
    }

  /** Planar blue, green, red values, the order both models were trained with. */
  private fun channels(bitmap: Bitmap, paddedWidth: Int, mean: FloatArray, deviation: FloatArray): FloatArray {
    val width = bitmap.width
    val height = bitmap.height
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    val plane = paddedWidth * height
    val data = FloatArray(3 * plane)
    for (channel in 0..2) {
      val shift = 8 * channel
      for (y in 0 until height) {
        for (x in 0 until width) {
          val value = (pixels[y * width + x] shr shift) and 0xFF
          data[channel * plane + y * paddedWidth + x] = (value / 255f - mean[channel]) / deviation[channel]
        }
      }
    }
    return data
  }

  override fun close() {
    detector.close()
    recognizer.close()
  }

  companion object {
    private const val DETECTOR = "ocr/ppocrv5_mobile_det.onnx"
    private const val RECOGNIZER = "ocr/vaipe_rec48.onnx"
    private const val DICTIONARY = "ocr/vaipe_vietnamese_dict.txt"
    private const val MAX_THREADS = 4
    private const val DETECTOR_MAX_SIDE = 1536
    private const val LINE_HEIGHT = 48
    private const val LINE_MIN_WIDTH = 320
    private const val LINE_MAX_WIDTH = 1280
    private val DETECTOR_MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
    private val DETECTOR_DEVIATION = floatArrayOf(0.229f, 0.224f, 0.225f)
    private val LINE_MEAN = floatArrayOf(0.5f, 0.5f, 0.5f)
    private val LINE_DEVIATION = floatArrayOf(0.5f, 0.5f, 0.5f)
  }
}
