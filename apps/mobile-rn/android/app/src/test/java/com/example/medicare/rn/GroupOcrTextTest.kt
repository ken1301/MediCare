package com.example.medicare.rn

import java.io.File
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupOcrTextTest {

  private val width = 200
  private val height = 100

  /** A probability map with one filled bar of text, turned around its centre. */
  private fun bar(w: Double, h: Double, degrees: Double, value: Float = 0.9f) = FloatArray(width * height) { i ->
    val dx = i % width - 100.0
    val dy = i / width - 50.0
    val c = cos(Math.toRadians(degrees))
    val s = sin(Math.toRadians(degrees))
    if (abs(dx * c + dy * s) <= w / 2 && abs(dy * c - dx * s) <= h / 2) value else 0f
  }

  @Test
  fun findsALevelLineAndWidensItByTheDetectorsMargin() {
    val box = findTextBoxes(bar(100.0, 10.0, 0.0), width, height).single()
    // margin = area * 1.5 / perimeter = 100 * 10 * 1.5 / 220 = 6.8 on every side
    val expected = floatArrayOf(43.2f, 38.2f, 156.8f, 38.2f, 156.8f, 61.8f, 43.2f, 61.8f)
    expected.forEachIndexed { i, value -> assertEquals(value, box[i], 0.6f) }
  }

  @Test
  fun followsATiltedLineFromItsTopLeftCorner() {
    val box = findTextBoxes(bar(100.0, 10.0, 8.0), width, height).single()
    val long = hypot((box[2] - box[0]).toDouble(), (box[3] - box[1]).toDouble())
    val short = hypot((box[6] - box[0]).toDouble(), (box[7] - box[1]).toDouble())
    assertEquals(113.6, long, 3.0)
    assertEquals(23.6, short, 3.0)
    assertEquals(8.0, Math.toDegrees(kotlin.math.atan2((box[3] - box[1]).toDouble(), (box[2] - box[0]).toDouble())), 1.0)
  }

  @Test
  fun dropsFaintAndTinyMarks() {
    assertTrue(findTextBoxes(bar(100.0, 10.0, 0.0, 0.5f), width, height).isEmpty())
    assertTrue(findTextBoxes(bar(4.0, 1.0, 0.0), width, height).isEmpty())
  }

  @Test
  fun keepsSeparateLinesApart() {
    val map = FloatArray(width * height) { i ->
      val x = i % width
      val y = i / width
      if (x in 20..150 && (y in 10..20 || y in 50..60)) 0.9f else 0f
    }
    assertEquals(2, findTextBoxes(map, width, height).size)
  }

  private val characters = listOf("", "a", "b", " ")

  private fun steps(vararg best: Int) = Array(best.size) { t -> FloatArray(4) { if (it == best[t]) 0.8f else 0.05f } }

  @Test
  fun decodesByMergingRepeatsUnlessABlankSeparatesThem() {
    assertEquals("aab b", decodeLine(steps(1, 1, 0, 1, 2, 2, 3, 2, 0), characters).text)
  }

  @Test
  fun anEmptyLineHasNoTextAndNoConfidence() {
    val line = decodeLine(steps(0, 0, 0), characters)
    assertEquals("", line.text)
    assertEquals(0f, line.confidence)
    assertEquals(0.8f, decodeLine(steps(0, 1, 2), characters).confidence, 0.001f)
  }

  @Test
  fun refusesADictionaryOfAnotherModel() {
    assertThrows(IllegalArgumentException::class.java) {
      decodeLine(arrayOf(floatArrayOf(0.1f, 0.8f, 0.1f)), listOf("", "a"))
    }
  }

  @Test
  fun bundledDictionaryCanWriteEveryVietnameseLetter() {
    val characters = File("../../../../artifacts/ocr/app/ocr/vaipe_vietnamese_dict.txt").readLines()
    assertEquals(characters.size, characters.toSet().size)
    val marks = listOf("", "\u0300", "\u0301", "\u0303", "\u0309", "\u0323")
    val letters = "aăâeêioôơuưy".flatMap { v -> marks.map { Normalizer.normalize(v + it, Normalizer.Form.NFC) } } + "đ"
    val missing = (letters + letters.map { it.uppercase() }).filter { it !in characters }
    assertEquals(emptyList<String>(), missing)
  }
}
