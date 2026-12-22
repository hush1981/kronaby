package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.dial.DialCapabilities
import io.github.jonassjoh.kronaby.core.dial.DialContent
import io.github.jonassjoh.kronaby.core.dial.DialInput
import io.github.jonassjoh.kronaby.core.dial.DialRequirement
import io.github.jonassjoh.kronaby.core.dial.DialSettings
import io.github.jonassjoh.kronaby.core.dial.DialWriter
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.dial.dialFeature
import io.github.jonassjoh.kronaby.core.dial.stepsDialAvailable
import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StepsDialTest {
    @Test
    fun nativeProgressDoesNotRenderOrInventAPhoneCount() {
        val feature = dialFeature(DialContent.STEPS)
        assertEquals(DialRequirement.STEPS, feature.requirement)
        assertEquals(4, feature.nativeMode)
        assertFalse(feature.usesWeather)
        assertNull(feature.render(DialSettings(content = DialContent.STEPS), DialInput()))
        assertNull(dialFeature(DialContent.RAIN).nativeMode)
    }

    @Test
    fun availabilityUsesCommandsAndPerDialScaleRatherThanModelNameOrRemoteFix() {
        val commands = mutableSetOf(WatchCommand.DEFAULT_COMPLICATIONS, WatchCommand.STEPS_DAY)
        val caps = DialCapabilities(3, hundredScaleDials = setOf(2))
        assertTrue(stepsDialAvailable(caps, commands::contains, 0))
        assertFalse(stepsDialAvailable(caps, commands::contains, 1))
        assertTrue(stepsDialAvailable(caps, commands::contains, 2))
        assertFalse(stepsDialAvailable(caps, commands::contains, -1))
        assertFalse(stepsDialAvailable(caps, commands::contains, 3))
        commands += WatchCommand.SHOW_VIEW
        assertFalse(stepsDialAvailable(caps, commands::contains, 0))
        commands -= WatchCommand.SHOW_VIEW
        commands -= WatchCommand.DEFAULT_COMPLICATIONS
        assertFalse(stepsDialAvailable(caps, commands::contains, 2))
        commands += WatchCommand.DEFAULT_COMPLICATIONS
        commands -= WatchCommand.STEPS_DAY
        assertFalse(stepsDialAvailable(caps, commands::contains, 0))
        assertFalse(stepsDialAvailable(DialCapabilities(), commands::contains, 0))
    }

    @Test
    fun reportedScaleBitAndOfficialLegacyFallbackStayDistinct() {
        val modern = DialCapabilities.parse(
            mapOf(21L to listOf(listOf(listOf(720L, 360L), 0L, 0L), listOf(listOf(360L), 8L, 3L))),
        )
        assertEquals(setOf(1), modern.hundredScaleDials)
        val unknownScale = DialCapabilities.parse(
            mapOf(21L to listOf(listOf(listOf(360L), 2L, 0L))),
        )
        assertTrue(unknownScale.hundredScaleDials.isEmpty())
        val legacy = DialCapabilities.parse(mapOf(1L to listOf(listOf(720L, 360L), listOf(360L))))
        assertEquals(setOf(1), legacy.hundredScaleDials)
        assertFailsWith<IllegalArgumentException> {
            DialCapabilities.parse(mapOf(21L to listOf(listOf(listOf(360L), "8", 0L))))
        }
    }

    @Test
    fun nativeStepsMixWithRemoteDialsAndRestorationWithoutTargetOrButtonWrites() = runTest {
        val packets = mutableListOf<Pair<WatchCommand, Any?>>()
        val watch = object : WatchCommandClient {
            override fun hasCommand(command: WatchCommand) = command != WatchCommand.REMOTE_DATA_CONFIG
            override suspend fun send(command: WatchCommand, encode: (Int) -> ByteArray) {
                packets += command to MessagePack.decode(encode(if (command == WatchCommand.REMOTE_DATA) 301 else 302))
            }
        }
        val writer = DialWriter(watch) { 3 }
        writer.show(listOf(5, 4), null, null)
        assertEquals<List<Pair<WatchCommand, Any?>>>(
            listOf(WatchCommand.DEFAULT_COMPLICATIONS to mapOf(302L to listOf(5L, 4L))),
            packets,
        )
        writer.show(listOf(3, 4), listOf(HandAngles(60, 90)), null)
        writer.show(listOf(5, 4), null, null)
        assertEquals(WatchCommand.REMOTE_DATA to mapOf(301L to listOf(60L, 90L)), packets[1])
        assertEquals(WatchCommand.DEFAULT_COMPLICATIONS to mapOf(302L to listOf(3L, 4L)), packets[2])
        assertEquals(packets.first(), packets.last())
        assertFalse(packets.any { it.first == WatchCommand.STEPS_TARGET || it.first == WatchCommand.STEPS_DAY })
        assertFailsWith<IllegalArgumentException> { WatchProtocol.defaultDials(302, listOf(99)) }
    }
}
