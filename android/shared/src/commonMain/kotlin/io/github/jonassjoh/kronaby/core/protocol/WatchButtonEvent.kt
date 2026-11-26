package io.github.jonassjoh.kronaby.core.protocol

// IDs from reference APK 12.14.4: watch.device.Button and ButtonAction.
// Definitions describe possible events, not support on every button or firmware.
enum class WatchButton(val wireId: Int) { TOP(0), CROWN(1), BOTTOM(2) }

enum class WatchGesture(val wireId: Int) {
    PRESS(1),
    LONG_PRESS(2),
    DOUBLE_PRESS(3),
    TRIPLE_PRESS(4),
    QUADRUPLE_PRESS(5),
    DOUBLE_LONG_PRESS(6),
    TRIPLE_LONG_PRESS(7),
    QUADRUPLE_LONG_PRESS(8),
    ULTRA_LONG_PRESS(11),
    LONG_PRESS_RELEASE(12),
}

data class WatchButtonEvent(val buttonId: Int, val gestureId: Int) {
    val button: WatchButton? get() = WatchButton.entries.find { it.wireId == buttonId }
    val gesture: WatchGesture? get() = WatchGesture.entries.find { it.wireId == gestureId }

    companion object {
        fun decode(payload: Any?): WatchButtonEvent {
            val values = payload as? List<*> ?: error("Button payload must be an array")
            require(values.size == 2) { "Button payload must contain button and gesture IDs" }
            return WatchButtonEvent(code(values[0]), code(values[1]))
        }

        private fun code(value: Any?): Int {
            require(value is Long && value in 0..Int.MAX_VALUE.toLong()) { "Invalid button or gesture ID" }
            return value.toInt()
        }
    }
}
