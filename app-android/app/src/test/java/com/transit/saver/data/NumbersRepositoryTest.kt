package com.transit.saver.data

import com.transit.saver.data.model.SavedNumber
import org.junit.Assert.assertEquals
import org.junit.Test

class NumbersRepositoryTest {

    @Test
    fun `new records are ordered newest first and duplicates are preserved`() {
        val records = listOf(
            SavedNumber("a", "12345", 1_000L),
            SavedNumber("b", "12345", 3_000L),
            SavedNumber("c", "67890", 2_000L),
        )

        val ordered = orderSavedNumbers(records)

        assertEquals(listOf("b", "c", "a"), ordered.map { it.id })
        assertEquals(2, ordered.count { it.number == "12345" })
    }

    @Test
    fun `legacy records without timestamps keep insertion history newest first`() {
        val records = listOf(
            SavedNumber("oldest", "11111"),
            SavedNumber("middle", "22222"),
            SavedNumber("newest", "33333"),
        )

        assertEquals(
            listOf("newest", "middle", "oldest"),
            orderSavedNumbers(records).map { it.id },
        )
    }

    @Test
    fun `timestamped records stay above legacy history`() {
        val records = listOf(
            SavedNumber("legacy", "11111"),
            SavedNumber("new", "22222", 10L),
        )

        assertEquals(listOf("new", "legacy"), orderSavedNumbers(records).map { it.id })
    }
}