package com.cpuYteam.cpuycheapdeviceedition

import com.cpuYteam.cpuycheapdeviceedition.system.HistoryStore
import com.cpuYteam.cpuycheapdeviceedition.system.SystemStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * The ring buffer is the one piece of cpuY that can fail silently: a wrap-around off by one
 * corrupts history without throwing, and nothing on screen would look obviously wrong. These run
 * against a temporary file rather than app storage, so no device is involved.
 */
class HistoryStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun file(): File = folder.newFile("history.bin")

    private fun sample(seconds: Long, percent: Int = 50) = HistoryStore.Sample(
        epochSeconds = seconds,
        batteryPercent = percent,
        charging = percent % 2 == 0,
        batteryTempC = 30.5f,
        memoryUsedFraction = 0.5f,
        thermal = SystemStats.Thermal.NONE,
        cpuPeakMHz = 1800,
    )

    @Test
    fun `an untouched file reads as empty`() {
        assertEquals(emptyList<HistoryStore.Sample>(), HistoryStore.readFrom(file()))
    }

    @Test
    fun `samples come back in the order they were written`() {
        val target = file()
        (1L..5L).forEach { HistoryStore.appendTo(target, sample(it * 60, percent = it.toInt())) }

        val read = HistoryStore.readFrom(target)
        assertEquals(5, read.size)
        assertEquals(listOf(60L, 120L, 180L, 240L, 300L), read.map { it.epochSeconds })
        assertEquals(listOf(1, 2, 3, 4, 5), read.map { it.batteryPercent })
    }

    @Test
    fun `every field survives a round trip`() {
        val target = file()
        HistoryStore.appendTo(target, sample(1_000L, percent = 73))

        val read = HistoryStore.readFrom(target).single()
        assertEquals(1_000L, read.epochSeconds)
        assertEquals(73, read.batteryPercent)
        assertEquals(false, read.charging)
        assertEquals(30.5f, read.batteryTempC, 0.05f)
        assertEquals(0.5f, read.memoryUsedFraction, 0.002f)
        assertEquals(SystemStats.Thermal.NONE, read.thermal)
        assertEquals(1800, read.cpuPeakMHz)
    }

    @Test
    fun `writing past capacity keeps the newest and drops the oldest`() {
        val target = file()
        val total = HistoryStore.CAPACITY + 25
        (1..total).forEach { HistoryStore.appendTo(target, sample(it.toLong())) }

        val read = HistoryStore.readFrom(target)
        assertEquals(HistoryStore.CAPACITY, read.size)
        // The oldest 25 are gone, and what remains is still in order, oldest first.
        assertEquals(26L, read.first().epochSeconds)
        assertEquals(total.toLong(), read.last().epochSeconds)
        assertEquals(read.map { it.epochSeconds }.sorted(), read.map { it.epochSeconds })
    }

    @Test
    fun `exactly capacity samples wrap without losing one`() {
        val target = file()
        (1..HistoryStore.CAPACITY).forEach { HistoryStore.appendTo(target, sample(it.toLong())) }

        val read = HistoryStore.readFrom(target)
        assertEquals(HistoryStore.CAPACITY, read.size)
        assertEquals(1L, read.first().epochSeconds)
        assertEquals(HistoryStore.CAPACITY.toLong(), read.last().epochSeconds)
    }

    @Test
    fun `the file never grows past its fixed size`() {
        val target = file()
        (1..HistoryStore.CAPACITY * 2).forEach { HistoryStore.appendTo(target, sample(it.toLong())) }

        val expected = 16L + HistoryStore.CAPACITY * 20L
        assertEquals(expected, target.length())
    }

    @Test
    fun `an unknown battery level round trips as unknown rather than zero`() {
        val target = file()
        HistoryStore.appendTo(target, sample(60L, percent = -1))
        assertEquals(-1, HistoryStore.readFrom(target).single().batteryPercent)
    }

    @Test
    fun `an unavailable temperature round trips as NaN`() {
        val target = file()
        HistoryStore.appendTo(target, sample(60L).copy(batteryTempC = Float.NaN))
        assertTrue(HistoryStore.readFrom(target).single().batteryTempC.isNaN())
    }

    @Test
    fun `a foreign file is discarded rather than misread`() {
        val target = file()
        target.writeBytes(ByteArray(200) { 0x7F })

        assertEquals(emptyList<HistoryStore.Sample>(), HistoryStore.readFrom(target))

        // And the next write starts a clean buffer instead of appending to garbage.
        HistoryStore.appendTo(target, sample(60L))
        assertEquals(listOf(60L), HistoryStore.readFrom(target).map { it.epochSeconds })
    }

    @Test
    fun `a truncated file is discarded rather than misread`() {
        val target = file()
        (1..10).forEach { HistoryStore.appendTo(target, sample(it.toLong())) }
        target.writeBytes(target.readBytes().copyOf(9))

        assertEquals(emptyList<HistoryStore.Sample>(), HistoryStore.readFrom(target))
        HistoryStore.appendTo(target, sample(99L))
        assertEquals(listOf(99L), HistoryStore.readFrom(target).map { it.epochSeconds })
    }

    @Test
    fun `every thermal level survives the byte it is stored in`() {
        val target = file()
        SystemStats.Thermal.entries.forEachIndexed { index, level ->
            HistoryStore.appendTo(target, sample((index + 1) * 60L).copy(thermal = level))
        }
        assertEquals(
            SystemStats.Thermal.entries.toList(),
            HistoryStore.readFrom(target).map { it.thermal },
        )
    }
}
