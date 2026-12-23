package com.giulio.contacts2xls.ui

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShorelineTest {

    private val shore = 348f
    private val round = 30f
    private val turn = 14f

    private fun line(vararg bays: Bay) = shoreline(shore, bays.toList(), round, turn)

    /** Due righe da 60, con le insenature che arrivano a [first] e [second]. */
    private fun rows(first: Float, second: Float) = line(Bay(0f, 60f, first), Bay(60f, 120f, second))

    private fun Bend.pointAt(angle: Float) =
        (x + radius * cos(angle * PI / 180)).toFloat() to (y + radius * sin(angle * PI / 180)).toFloat()

    @Test
    fun `senza insenature la riva è dritta`() {
        assertEquals(emptyList<Bend>(), line())
        assertEquals(emptyList<Bend>(), line(Bay(0f, 60f, shore)))
    }

    @Test
    fun `un'insenatura è una pillola raccordata alla riva`() {
        val bends = line(Bay(60f, 120f, 40f))

        assertEquals(
            listOf(
                Bend(shore - turn, 60f - turn, turn, start = 0f, sweep = 90f),
                Bend(40f + round, 90f, round, start = 270f, sweep = -90f),
                Bend(40f + round, 90f, round, start = 180f, sweep = -90f),
                Bend(shore - turn, 120f + turn, turn, start = -90f, sweep = 90f),
            ),
            bends,
        )
    }

    @Test
    fun `due insenature vicine si uniscono in una sola`() {
        val bends = rows(40f, 40f)

        // Una sola curva stretta fra le due, a metà strada, che non arriva alla riva.
        val notch = bends.single { it.radius == turn && it.x < shore - turn }
        assertEquals(60f, notch.y, 0.01f)
        assertTrue("${notch.x}", notch.x + turn < 40f + round)
    }

    @Test
    fun `mentre cresce la linea resta liscia`() {
        for (first in 0..32) for (second in 0..32) {
            val bends = rows(shore - first * 10f, shore - second * 10f)
            for ((bend, next) in bends.zipWithNext()) {
                val (x, y) = bend.pointAt(bend.start + bend.sweep)
                val (nextX, nextY) = next.pointAt(next.start)
                // Fra due curve si va dritti, in orizzontale o in verticale: se no ci sarebbe uno spigolo.
                assertTrue("$first, $second: da $bend a $next", abs(x - nextX) < 0.05f || abs(y - nextY) < 0.05f)
            }
        }
    }

    @Test
    fun `mentre cresce la linea non salta`() {
        fun notchX(second: Float) = rows(40f, second).filter { it.radius == turn }.minOf { it.x }

        var x = notchX(40f)
        var second = 40f
        while (second < shore) {
            second += 1f
            val next = notchX(second)
            assertTrue("a $second passa da $x a $next", abs(next - x) < 4f)
            x = next
        }
        assertEquals(shore - turn, x, 0.01f)
    }

    @Test
    fun `angoli più stretti della palla`() {
        // Le righe del file: angoli da 6 e curve da 12, una riga che cresce accanto a una già larga.
        for (end in 0..300 step 5) {
            val bends = shoreline(300f, listOf(Bay(0f, 60f, 10f), Bay(60f, 120f, end.toFloat())), round = 6f, turn = 12f)
            assertTrue("$end: $bends", bends.none { it.x.isNaN() || it.y.isNaN() || it.start.isNaN() || it.sweep.isNaN() })
        }
    }
}
