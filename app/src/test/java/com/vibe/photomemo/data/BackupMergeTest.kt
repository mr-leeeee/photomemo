package com.vibe.photomemo.data

import org.junit.Assert.assertEquals
import org.junit.Test

class BackupMergeTest {

    private fun entry(id: String) = Entry(
        id = id,
        photo = "$id.jpg",
        takenAt = 1L,
        recordedAt = 1L,
    )

    @Test
    fun `only records missing from current are added`() {
        val current = MemoData(entries = listOf(entry("1"), entry("2")))
        val backup = MemoData(entries = listOf(entry("1"), entry("2"), entry("3"), entry("4")))

        val result = BackupMerge.merge(current, backup)

        assertEquals(listOf("1", "2", "3", "4"), result.data.entries.map { it.id })
        assertEquals(2, result.addedEntries)
    }

    @Test
    fun `series are merged without duplicates`() {
        val current = MemoData(series = listOf(Series("s1", "기존", 1L)))
        val backup = MemoData(
            series = listOf(Series("s1", "기존", 1L), Series("s2", "복원", 2L)),
        )

        val result = BackupMerge.merge(current, backup)

        assertEquals(listOf("s1", "s2"), result.data.series.map { it.id })
        assertEquals(0, result.addedEntries)
    }

    @Test
    fun `restoring into an empty app keeps everything`() {
        val backup = MemoData(
            entries = listOf(entry("1"), entry("2")),
            series = listOf(Series("s1", "묶음", 1L)),
        )

        val result = BackupMerge.merge(MemoData(), backup)

        assertEquals(2, result.addedEntries)
        assertEquals(2, result.data.entries.size)
        assertEquals(1, result.data.series.size)
    }
}