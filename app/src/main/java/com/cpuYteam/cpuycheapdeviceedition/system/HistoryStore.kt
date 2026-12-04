package com.cpuYteam.cpuycheapdeviceedition.system

import android.content.Context
import java.io.File
import java.io.RandomAccessFile

/**
 * A rolling record of what the device has been doing.
 *
 * Every other reading in cpuY is a snapshot: 47%, 38.2 °C, 3.1 GB. A snapshot of your own phone
 * isn't very interesting — the last few hours of it is. This keeps a day of samples so the app can
 * draw battery drain, thermals, memory pressure and clock behaviour over time.
 *
 * Storage is a fixed-size ring buffer in a single file: the size never grows, the oldest sample is
 * overwritten by the newest, and a write is one seek plus twenty bytes. Nothing here leaves the
 * device — the file lives in the app's private directory and is wiped with the app.
 *
 * Every function blocks on file IO. Call them off the main thread.
 */
object HistoryStore {

    /** One moment in time. Unknown readings are -1 / NaN rather than a plausible-looking zero. */
    data class Sample(
        val epochSeconds: Long,
        /** 0..100, or -1 when the platform wouldn't say. */
        val batteryPercent: Int,
        val charging: Boolean,
        /** Degrees Celsius, or NaN. */
        val batteryTempC: Float,
        /** 0..1. */
        val memoryUsedFraction: Float,
        val thermal: SystemStats.Thermal,
        /** Peak core clock at that moment in MHz, or 0 where the device hides cpufreq. */
        val cpuPeakMHz: Int,
    )

    /** 24 hours at one sample a minute, plus room for the app sampling a little faster. */
    const val CAPACITY = 2880

    /** How close together two samples are allowed to be. Both callers poll faster than this. */
    private const val MIN_INTERVAL_SECONDS = 55L

    /** A gap wider than this is a period the app wasn't running — charts break the line there. */
    const val GAP_SECONDS = 300L

    private const val FILE_NAME = "history.bin"
    private const val MAGIC = 0x63707559 // "cpuY"
    private const val VERSION = 1
    private const val HEADER_BYTES = 16L
    private const val RECORD_BYTES = 20L

    private val lock = Any()

    /** Cached so the common case — "too soon, skip" — costs no file access at all. */
    @Volatile
    private var lastWrittenAt = Long.MIN_VALUE

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)

    /**
     * Takes a sample if enough time has passed since the last one, and returns whether it did.
     *
     * Both the app and the status service call this on their own schedules; the interval check is
     * what stops them from recording twice for the same minute.
     */
    fun record(context: Context, force: Boolean = false): Boolean {
        val now = System.currentTimeMillis() / 1000
        if (!force) {
            val last = knownLastTimestamp(context)
            // A clock that has moved backwards (manual change, timezone-less boot) would otherwise
            // freeze recording until real time caught up, so treat it as reason to sample.
            if (last != Long.MIN_VALUE && now >= last && now - last < MIN_INTERVAL_SECONDS) return false
        }

        val battery = SystemStats.battery(context)
        val memory = SystemStats.memory(context)
        val peakKHz = runCatching { CpuInfo.cores().maxOfOrNull { it.currentFreqKHz } ?: 0L }
            .getOrDefault(0L)

        append(
            context,
            Sample(
                epochSeconds = now,
                batteryPercent = battery.percent,
                charging = battery.isCharging,
                batteryTempC = if (battery.temperature > 0f) battery.temperature else Float.NaN,
                memoryUsedFraction = memory.usedFraction,
                thermal = SystemStats.thermal(context),
                cpuPeakMHz = if (peakKHz > 0) (peakKHz / 1000).toInt().coerceAtMost(Short.MAX_VALUE.toInt()) else 0,
            ),
        )
        return true
    }

    /** Samples from [sinceEpochSeconds] onwards, oldest first. */
    fun samples(context: Context, sinceEpochSeconds: Long = 0L): List<Sample> =
        readAll(context).filter { it.epochSeconds >= sinceEpochSeconds }

    fun clear(context: Context) {
        synchronized(lock) {
            runCatching { file(context).delete() }
            lastWrittenAt = Long.MIN_VALUE
        }
    }

    // MARK: - File format
    //
    // header  magic:int  version:int  count:int  head:int
    // record  epochSeconds:long  battery:short  flags:byte  thermal:byte
    //         tempDeciC:short  memPermille:short  cpuMHz:short  reserved:short

    private fun append(context: Context, sample: Sample) {
        appendTo(file(context), sample)
        lastWrittenAt = sample.epochSeconds
    }

    /**
     * The file half of [append], separated from Context so the ring buffer can be exercised
     * directly against a temporary file. Wrap-around and corruption recovery are the two things
     * here that would fail silently, which makes them the two worth testing.
     */
    internal fun appendTo(target: File, sample: Sample) {
        synchronized(lock) {
            runCatching {
                RandomAccessFile(target, "rw").use { raf ->
                    // A missing, truncated or foreign file is started over rather than repaired.
                    val header = if (raf.length() < HEADER_BYTES) null else raf.readHeader()
                    if (header == null) {
                        raf.setLength(0)
                        raf.writeHeader(0, 0)
                    }
                    var count = header?.first ?: 0
                    var head = header?.second ?: 0

                    raf.seek(HEADER_BYTES + head * RECORD_BYTES)
                    raf.writeLong(sample.epochSeconds)
                    raf.writeShort(sample.batteryPercent.coerceIn(-1, 100))
                    raf.writeByte(if (sample.charging) 1 else 0)
                    raf.writeByte(sample.thermal.ordinal)
                    raf.writeShort(
                        if (sample.batteryTempC.isNaN()) Short.MIN_VALUE.toInt()
                        else (sample.batteryTempC * 10f).toInt().coerceIn(-3000, 3000),
                    )
                    raf.writeShort((sample.memoryUsedFraction * 1000f).toInt().coerceIn(0, 1000))
                    raf.writeShort(sample.cpuPeakMHz.coerceIn(0, Short.MAX_VALUE.toInt()))
                    raf.writeShort(0)

                    head = (head + 1) % CAPACITY
                    count = (count + 1).coerceAtMost(CAPACITY)
                    raf.writeHeader(count, head)
                }
            }
        }
    }

    private fun readAll(context: Context): List<Sample> = readFrom(file(context))

    /** The file half of [readAll]. See [appendTo]. */
    internal fun readFrom(target: File): List<Sample> = synchronized(lock) {
        runCatching {
            if (!target.exists()) return emptyList()
            RandomAccessFile(target, "r").use { raf ->
                val header = raf.readHeader() ?: return emptyList()
                val (count, head) = header
                if (count <= 0) return emptyList()

                // The ring's oldest entry sits just past the write head once it has wrapped.
                val start = if (count < CAPACITY) 0 else head
                (0 until count).mapNotNull { offset ->
                    val slot = (start + offset) % CAPACITY
                    raf.seek(HEADER_BYTES + slot * RECORD_BYTES)
                    readRecord(raf)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun readRecord(raf: RandomAccessFile): Sample? = runCatching {
        val epoch = raf.readLong()
        if (epoch <= 0) return null
        val percent = raf.readShort().toInt()
        val flags = raf.readByte().toInt()
        val thermalOrdinal = raf.readByte().toInt()
        val tempDeci = raf.readShort().toInt()
        val memPermille = raf.readShort().toInt()
        val cpuMHz = raf.readShort().toInt()
        raf.readShort()

        Sample(
            epochSeconds = epoch,
            batteryPercent = percent,
            charging = flags and 1 == 1,
            batteryTempC = if (tempDeci == Short.MIN_VALUE.toInt()) Float.NaN else tempDeci / 10f,
            memoryUsedFraction = memPermille / 1000f,
            thermal = SystemStats.Thermal.entries.getOrElse(thermalOrdinal) {
                SystemStats.Thermal.UNKNOWN
            },
            cpuPeakMHz = cpuMHz,
        )
    }.getOrNull()

    /** count to head, or null when the file isn't ours or is truncated. */
    private fun RandomAccessFile.readHeader(): Pair<Int, Int>? = runCatching {
        seek(0)
        if (readInt() != MAGIC) return null
        if (readInt() != VERSION) return null
        val count = readInt()
        val head = readInt()
        if (count !in 0..CAPACITY || head !in 0 until CAPACITY) return null
        count to head
    }.getOrNull()

    private fun RandomAccessFile.writeHeader(count: Int, head: Int) {
        seek(0)
        writeInt(MAGIC)
        writeInt(VERSION)
        writeInt(count)
        writeInt(head)
    }

    private fun knownLastTimestamp(context: Context): Long {
        if (lastWrittenAt != Long.MIN_VALUE) return lastWrittenAt
        val newest = readAll(context).lastOrNull()?.epochSeconds ?: return Long.MIN_VALUE
        lastWrittenAt = newest
        return newest
    }
}
