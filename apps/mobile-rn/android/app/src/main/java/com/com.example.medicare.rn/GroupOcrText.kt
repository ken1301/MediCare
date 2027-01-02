package com.example.medicare.rn

import kotlin.math.abs
import kotlin.math.hypot

private const val PIXEL_THRESHOLD = 0.3f
private const val BOX_THRESHOLD = 0.6
private const val MARGIN_RATIO = 1.5
private const val MIN_SIDE = 3.0

class DecodedLine(val text: String, val confidence: Float)

/** Reads one line from per-step class probabilities; class 0 means "no character". */
fun decodeLine(steps: Array<FloatArray>, characters: List<String>): DecodedLine {
  require(steps.all { it.size == characters.size }) { "The dictionary does not belong to this model" }
  val text = StringBuilder()
  var previous = 0
  var total = 0f
  var count = 0
  for (step in steps) {
    var best = 0
    for (i in 1 until step.size) if (step[i] > step[best]) best = i
    if (best != 0 && best != previous) {
      text.append(characters[best])
      total += step[best]
      count++
    }
    previous = best
  }
  return DecodedLine(text.toString(), if (count == 0) 0f else total / count)
}

/**
 * Text boxes in a detector's probability map, each as four corners from the top
 * left, clockwise. Same steps as PaddleOCR's DB post-processing: connected
 * pixels, smallest rectangle around them, mean score, then a margin.
 */
fun findTextBoxes(map: FloatArray, width: Int, height: Int): List<FloatArray> {
  val seen = BooleanArray(map.size)
  val stack = IntArray(map.size)
  val boxes = mutableListOf<FloatArray>()
  for (start in map.indices) {
    if (seen[start] || map[start] <= PIXEL_THRESHOLD) continue
    // The leftmost and rightmost pixel of each row are enough for the outline.
    val rows = HashMap<Int, IntArray>()
    var size = 0
    stack[size++] = start
    seen[start] = true
    while (size > 0) {
      val at = stack[--size]
      val x = at % width
      val y = at / width
      val ends = rows.getOrPut(y) { intArrayOf(x, x) }
      if (x < ends[0]) ends[0] = x
      if (x > ends[1]) ends[1] = x
      for (ny in maxOf(0, y - 1)..minOf(height - 1, y + 1)) {
        for (nx in maxOf(0, x - 1)..minOf(width - 1, x + 1)) {
          val next = ny * width + nx
          if (!seen[next] && map[next] > PIXEL_THRESHOLD) {
            seen[next] = true
            stack[size++] = next
          }
        }
      }
    }
    val points = rows.flatMap { (y, ends) ->
      listOf(doubleArrayOf(ends[0].toDouble(), y.toDouble()), doubleArrayOf(ends[1].toDouble(), y.toDouble()))
    }
    val box = smallestRectangle(points) ?: continue
    if (minOf(box.along, box.across) < MIN_SIDE || box.meanScore(map, width, height) < BOX_THRESHOLD) continue
    boxes.add(box.grown(box.along * box.across * MARGIN_RATIO / (2 * (box.along + box.across))).corners())
  }
  return boxes
}

/** A rectangle by centre, direction (ux, uy) and its sides along and across it. */
private class Rectangle(
  val x: Double,
  val y: Double,
  val ux: Double,
  val uy: Double,
  val along: Double,
  val across: Double,
) {
  fun grown(margin: Double) = Rectangle(x, y, ux, uy, along + 2 * margin, across + 2 * margin)

  private fun points() = listOf(-1 to -1, 1 to -1, 1 to 1, -1 to 1).map { (a, b) ->
    val p = a * along / 2
    val q = b * across / 2
    doubleArrayOf(x + p * ux - q * uy, y + p * uy + q * ux)
  }

  fun corners(): FloatArray {
    val byX = points().sortedBy { it[0] }
    val left = byX.take(2).sortedBy { it[1] }
    val right = byX.drop(2).sortedBy { it[1] }
    return listOf(left[0], right[0], right[1], left[1]).flatMap { listOf(it[0].toFloat(), it[1].toFloat()) }.toFloatArray()
  }

  fun meanScore(map: FloatArray, width: Int, height: Int): Double {
    val points = points()
    var sum = 0.0
    var count = 0
    for (py in maxOf(0, points.minOf { it[1] }.toInt())..minOf(height - 1, points.maxOf { it[1] }.toInt() + 1)) {
      for (px in maxOf(0, points.minOf { it[0] }.toInt())..minOf(width - 1, points.maxOf { it[0] }.toInt() + 1)) {
        val dx = px - x
        val dy = py - y
        if (abs(dx * ux + dy * uy) <= along / 2 + 1e-6 && abs(dy * ux - dx * uy) <= across / 2 + 1e-6) {
          sum += map[py * width + px]
          count++
        }
      }
    }
    return if (count == 0) 0.0 else sum / count
  }
}

/** The smallest-area rectangle has one side along an edge of the convex hull. */
private fun smallestRectangle(points: List<DoubleArray>): Rectangle? {
  val hull = convexHull(points)
  if (hull.size < 3) return null
  var best: Rectangle? = null
  for (i in hull.indices) {
    val a = hull[i]
    val b = hull[(i + 1) % hull.size]
    val length = hypot(b[0] - a[0], b[1] - a[1])
    val ux = (b[0] - a[0]) / length
    val uy = (b[1] - a[1]) / length
    val p = hull.map { it[0] * ux + it[1] * uy }
    val q = hull.map { it[1] * ux - it[0] * uy }
    val along = p.max() - p.min()
    val across = q.max() - q.min()
    if (best == null || along * across < best.along * best.across) {
      val pc = (p.max() + p.min()) / 2
      val qc = (q.max() + q.min()) / 2
      best = Rectangle(pc * ux - qc * uy, pc * uy + qc * ux, ux, uy, along, across)
    }
  }
  return best
}

private fun convexHull(points: List<DoubleArray>): List<DoubleArray> {
  val sorted = points.distinctBy { it[0] to it[1] }.sortedWith(compareBy({ it[0] }, { it[1] }))
  if (sorted.size < 3) return sorted
  fun half(list: List<DoubleArray>): List<DoubleArray> {
    val chain = mutableListOf<DoubleArray>()
    for (p in list) {
      while (chain.size >= 2) {
        val a = chain[chain.size - 2]
        val b = chain[chain.size - 1]
        if ((b[0] - a[0]) * (p[1] - a[1]) - (b[1] - a[1]) * (p[0] - a[0]) > 0) break
        chain.removeAt(chain.size - 1)
      }
      chain.add(p)
    }
    return chain.dropLast(1)
  }
  return half(sorted) + half(sorted.reversed())
}
