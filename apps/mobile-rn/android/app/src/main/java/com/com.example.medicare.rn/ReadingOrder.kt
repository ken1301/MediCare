package com.example.medicare.rn

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** A recognised line and its four corners: x, y from the top left, clockwise. */
class PlacedLine(val text: String, val corners: FloatArray)

private const val MIN_ASPECT_FOR_SLANT = 3f
private const val MAX_SLANT_RADIANS = 0.35

/**
 * Engines return lines in blocks, so a quantity column ("20 viên") or an
 * instruction can come out far from its medicine. Rebuild the page row by row:
 * lines whose centres sit at the same height join, left to right. Heights are
 * measured along the page's own slant; on a photo tilted by a few degrees the
 * right column would otherwise join the row above or below.
 */
fun readingOrder(lines: List<PlacedLine>): String {
  val slant = pageSlant(lines)
  val c = cos(slant)
  val s = sin(slant)
  class Cell(val text: String, val x: Double, val y: Double, val height: Double)
  val cells = lines.map { line ->
    val p = line.corners
    val centreX = (p[0] + p[2] + p[4] + p[6]) / 4.0
    val centreY = (p[1] + p[3] + p[5] + p[7]) / 4.0
    Cell(
      line.text,
      centreX * c + centreY * s - lineWidth(p) / 2,
      centreY * c - centreX * s,
      lineHeight(p),
    )
  }
  val rows = mutableListOf<MutableList<Cell>>()
  for (cell in cells.sortedBy { it.y }) {
    val row = rows.lastOrNull()
    if (row != null && abs(cell.y - row.map { it.y }.average()) < cell.height * 0.5) {
      row.add(cell)
    } else {
      rows.add(mutableListOf(cell))
    }
  }
  return rows.joinToString("\n") { row -> row.sortedBy { it.x }.joinToString("  ") { it.text } }
}

private fun lineWidth(p: FloatArray) = hypot((p[2] - p[0]).toDouble(), (p[3] - p[1]).toDouble())

private fun lineHeight(p: FloatArray) = hypot((p[6] - p[0]).toDouble(), (p[7] - p[1]).toDouble())

/** Median direction of the long lines; short ones are too noisy to tell. */
private fun pageSlant(lines: List<PlacedLine>): Double {
  val angles = lines
    .map { it.corners }
    .filter { lineWidth(it) > MIN_ASPECT_FOR_SLANT * lineHeight(it) }
    .map { atan2((it[3] - it[1]).toDouble(), (it[2] - it[0]).toDouble()) }
    .filter { abs(it) < MAX_SLANT_RADIANS }
    .sorted()
  if (angles.isEmpty()) return 0.0
  val middle = angles.size / 2
  return if (angles.size % 2 == 1) angles[middle] else (angles[middle - 1] + angles[middle]) / 2
}
