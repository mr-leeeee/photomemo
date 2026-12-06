package com.vibe.photomemo.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class MemoStoreTest {

    private fun entry(id: String) = Entry(
        id = id,
        photo = "$id.jpg",
        thumb = "$id.jpg",
        takenAt = 10L,
        recordedAt = 11L,
        lat = 37.5,
        lng = 127.0,
        place = "서울",
        note = "첫 사진",
        seriesId = "s1",
    )

    @Test
    fun `round trip keeps entries and series`() {
        val dir = Files.createTempDirectory("memo-store").toFile()
        val store = MemoStore(File(dir, "memo.json"))
        val series = Series("s1", "공사 진행", 3L)
        val first = entry("a")
        store.save(MemoData(listOf(first), listOf(series)))
        store.save(
            MemoData(
                entries = listOf(first, first.copy(id = "b", photo = "b.jpg")),
                series = listOf(series),
            ),
        )

        val loaded = store.load()
        assertTrue(loaded.ok)
        assertEquals(2, loaded.data.entries.size)
        assertEquals("서울", loaded.data.entries[0].place)
        assertEquals("공사 진행", loaded.data.series.single().title)
        assertEquals("s1", loaded.data.entries[1].seriesId)
    }

    @Test
    fun `old records load with default alignment, and alignment survives a save`() {
        val dir = Files.createTempDirectory("memo-align").toFile()
        val file = File(dir, "memo.json")
        file.writeText(
            """{"entries":[{"id":"a","photo":"a.jpg","takenAt":1,"recordedAt":2}]}""",
        )
        val store = MemoStore(file)
        val old = store.load()
        assertTrue(old.ok)
        assertEquals(1f, old.data.entries.single().alignScale)
        assertEquals(0f, old.data.entries.single().alignX)

        store.save(MemoData(entries = listOf(entry("a").copy(alignX = 0.1f, alignScale = 2f))))
        val saved = store.load().data.entries.single()
        assertEquals(0.1f, saved.alignX)
        assertEquals(2f, saved.alignScale)
    }

    @Test
    fun `broken file is reported unhealthy`() {
        val dir = Files.createTempDirectory("memo-broken").toFile()
        val broken = File(dir, "memo.json")
        broken.writeText("{ not json")
        val loaded = MemoStore(broken).load()
        assertEquals(0, loaded.data.entries.size)
        assertFalse(loaded.ok)
    }

    @Test
    fun `missing file is not treated as a valid empty record`() {
        val dir = Files.createTempDirectory("memo-missing").toFile()
        val loaded = MemoStore(File(dir, "memo.json")).load()
        assertFalse(loaded.ok)
    }

    @Test
    fun `previous save is recovered when current file is lost`() {
        val dir = Files.createTempDirectory("memo-backup").toFile()
        val file = File(dir, "memo.json")
        val store = MemoStore(file)
        store.save(MemoData(entries = listOf(entry("a"))))
        store.save(MemoData(entries = listOf(entry("a"), entry("b"))))

        file.delete()
        val loaded = store.load()
        assertTrue(loaded.ok)
        assertEquals(listOf("a"), loaded.data.entries.map { it.id })
    }
}
