package com.example.yingshizhuizong

import com.example.yingshizhuizong.widget.WidgetRotation
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetRotationTest {

    @Test
    fun `fewer items than batch size returns all`() {
        val all = listOf("a", "b", "c")
        assertEquals(all, WidgetRotation.pickBatch(all, offset = 5, batchSize = 5))
    }

    @Test
    fun `offset zero takes the first batch`() {
        val all = (1..10).map { "m$it" }
        assertEquals(
            listOf("m1", "m2", "m3"),
            WidgetRotation.pickBatch(all, offset = 0, batchSize = 3)
        )
    }

    @Test
    fun `next offset takes the following batch`() {
        val all = (1..10).map { "m$it" }
        assertEquals(
            listOf("m2", "m3", "m4"),
            WidgetRotation.pickBatch(all, offset = 1, batchSize = 3)
        )
    }

    @Test
    fun `wrap around to the beginning at the end of the list`() {
        val all = (1..5).map { "m$it" }
        // offset 4 → m5, m1, m2
        assertEquals(
            listOf("m5", "m1", "m2"),
            WidgetRotation.pickBatch(all, offset = 4, batchSize = 3)
        )
    }

    @Test
    fun `offset larger than list wraps correctly`() {
        val all = (1..4).map { "m$it" }
        // offset 6 → 6 % 4 = 2 → m3, m4
        assertEquals(
            listOf("m3", "m4"),
            WidgetRotation.pickBatch(all, offset = 6, batchSize = 2)
        )
    }

    @Test
    fun `empty list gives empty batch`() {
        assertEquals(emptyList<String>(), WidgetRotation.pickBatch(emptyList<String>(), 0, 5))
    }
}