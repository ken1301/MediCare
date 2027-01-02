package com.example.medicare.rn

import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingOrderTest {

  /** A line box on a page turned by [degrees] around the top left corner. */
  private fun line(text: String, left: Float, top: Float, width: Float, degrees: Double = 0.0, height: Float = 30f): PlacedLine {
    val c = cos(Math.toRadians(degrees)).toFloat()
    val s = sin(Math.toRadians(degrees)).toFloat()
    fun turn(x: Float, y: Float) = listOf(x * c - y * s, x * s + y * c)
    val corners = turn(left, top) + turn(left + width, top) + turn(left + width, top + height) + turn(left, top + height)
    return PlacedLine(text, corners.toFloatArray())
  }

  private fun prescription(degrees: Double) = listOf(
    line("Họ tên: Cao Văn Nghĩa", 60f, 100f, 280f, degrees),
    line("1. Diovan 80mg", 60f, 145f, 200f, degrees),
    line("Ngày uống 1 lần, mỗi lần 1 viên", 80f, 190f, 400f, degrees),
    line("Tuổi: 46", 700f, 100f, 110f, degrees),
    line("13 viên", 700f, 145f, 90f, degrees),
  )

  private val expected =
    "Họ tên: Cao Văn Nghĩa  Tuổi: 46\n1. Diovan 80mg  13 viên\nNgày uống 1 lần, mỗi lần 1 viên"

  @Test
  fun joinsColumnsOfAStraightPage() {
    assertEquals(expected, readingOrder(prescription(0.0)))
  }

  @Test
  fun joinsColumnsOfAPageTurnedEitherWay() {
    assertEquals(expected, readingOrder(prescription(4.0)))
    assertEquals(expected, readingOrder(prescription(-4.0)))
  }

  @Test
  fun shortLinesDoNotSetTheSlant() {
    val marks = (0 until 9).map { line("*", 900f, 400f + 45f * it, 30f, 25.0) }
    assertEquals(expected, readingOrder(prescription(0.0) + marks).lines().take(3).joinToString("\n"))
  }

  @Test
  fun readsAPageWithoutLinesAsEmpty() {
    assertEquals("", readingOrder(emptyList()))
  }
}
