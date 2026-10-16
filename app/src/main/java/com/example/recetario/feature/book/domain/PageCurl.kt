package com.example.recetario.feature.book.domain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class CurlPoint(val x: Float, val angle: Float, val lift: Float)

class PageCurl(private val width: Float, progress: Float, maxRadius: Float) {

    private val p = progress.coerceIn(0f, 1f)
    private val line = width * (1f - p)
    private val radius = maxRadius * sin(PI * p).toFloat()

    val shadow: Float = sin(PI * p).toFloat()

    fun at(u: Float): CurlPoint {
        if (u <= line) return CurlPoint(u, 0f, 0f)
        val d = u - line
        val halfTurn = PI.toFloat() * radius
        if (radius <= 0f || d >= halfTurn) return CurlPoint(2 * line - u + halfTurn, PI.toFloat(), 2 * radius)
        val angle = d / radius
        return CurlPoint(line + radius * sin(angle), angle, radius * (1f - cos(angle)))
    }

    val farthest: Float
        get() = if (line >= width) width else maxOf(at(width).x, line + radius)
}
