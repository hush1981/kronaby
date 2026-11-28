package io.github.jonassjoh.kronaby.android.app

import android.app.Application
import java.io.File

class KronabyApplication : Application() {
    private val slotPreferences by lazy { getSharedPreferences("watch-slots", MODE_PRIVATE) }

    /** Fork: one runtime per watch slot, all running at the same time. Created on first use. */
    val runtimes: List<WatchRuntime> get() = slots

    private val slots: MutableList<WatchRuntime> by lazy {
        val count = slotPreferences.getInt(COUNT, 1).coerceIn(1, MAX_SLOTS)
        MutableList(count) { createRuntime(it) }
    }

    /** The watch the app's screens currently show. */
    val watchRuntime: WatchRuntime
        get() = slots[slotPreferences.getInt(SELECTED, 0).coerceIn(0, slots.lastIndex)]

    private fun createRuntime(slot: Int) = WatchRuntime(this, slot) { address ->
        slots.any { it.slot != slot && it.currentAddress.equals(address, ignoreCase = true) }
    }

    fun selectSlot(slot: Int) {
        slotPreferences.edit().putInt(SELECTED, slot.coerceIn(0, slots.lastIndex)).apply()
    }

    /** Adds a slot for another simultaneously connected watch and shows it. */
    fun addSlot(): Int? {
        if (slots.size >= MAX_SLOTS) return null
        val slot = slots.size
        slots += createRuntime(slot)
        slotPreferences.edit().putInt(COUNT, slots.size).putInt(SELECTED, slot).apply()
        return slot
    }

    /** Only the last slot can be removed, so slot numbers (and their stored settings) never shift. */
    fun removeLastSlot(): Boolean {
        if (slots.size <= 1) return false
        val last = slots.removeAt(slots.lastIndex)
        last.disconnect()
        slotPreferences.edit().putInt(COUNT, slots.size).putInt(SELECTED, 0).apply()
        return true
    }

    override fun onCreate() {
        super.onCreate()
        // Keep the last crash's stack trace so the next start can put it into the diagnostics log.
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { crashFile(this).writeText(error.stackTraceToString().take(MAX_CRASH_CHARS)) }
            previous?.uncaughtException(thread, error)
        }
    }

    companion object {
        private const val MAX_CRASH_CHARS = 8_000
        private const val COUNT = "count"
        private const val SELECTED = "selected"
        const val MAX_SLOTS = 4

        fun crashFile(application: Application): File = application.filesDir.resolve("last-crash.txt")
    }
}
