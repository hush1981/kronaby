package io.github.jonassjoh.kronaby.android.dial

import io.github.jonassjoh.kronaby.core.dial.DialConfiguration
import io.github.jonassjoh.kronaby.core.dial.DialContent
import io.github.jonassjoh.kronaby.core.dial.DialSettings
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.dial.WatchFaceMode
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ShownFaceTest {
    private val berlin = ZoneId.of("Europe/Berlin")

    // Saturday 2026-11-28, 15:20 in Berlin (UTC+1).
    private val now = Instant.parse("2026-11-28T14:20:00Z")

    private fun face(right: DialSettings, left: DialSettings, mode: WatchFaceMode = WatchFaceMode.MANAGED) =
        DialConfiguration(configured = true, dials = listOf(DialSettings(), right, left), mode = mode)

    @Test
    fun storedFaceRoundTripsAndInvalidTextReadsAsNothing() {
        val shown = ShownFace(3, setOf(2), listOf(5, 10, 28), listOf(null, HandAngles(123, 45), null))
        assertEquals("3;2;5|10:123:45|28", ShownFaceCodec.encode(shown))
        assertEquals(shown, ShownFaceCodec.decode(ShownFaceCodec.encode(shown)))
        assertEquals(ShownFace(), ShownFaceCodec.decode(ShownFaceCodec.encode(ShownFace())))

        listOf("", "3", "3;2", "4;;5", "3;7;5", "3;;5:1", "3;;5:360:0", "3;;5|5|5|5", "x;;5").forEach {
            assertNull(ShownFaceCodec.decode(it), it)
        }
    }

    @Test
    fun clockContentHasHandsOnBothSubdialsBeforeAnythingIsWritten() {
        val state = DialState(
            configuration = face(
                right = DialSettings(content = DialContent.WORLD_TIME, zone = "Asia/Tokyo"),
                left = DialSettings(content = DialContent.DAY_OF_WEEK),
            ),
        )

        // Tokyo is 23:20: eleven on a twelve-hour dial, plus ten degrees for the twenty minutes.
        assertEquals(HandAngles(340, 120), state.previewHands(1, now, berlin))
        // Saturday is the last of seven marks after Sunday at the top.
        assertEquals(HandAngles(308, 308), state.previewHands(2, now, berlin))
        assertEquals(HandAngles(100, 120), state.previewHands(0, now, berlin))
    }

    @Test
    fun remoteDataKeepsItsLastWrittenHandAcrossAReload() {
        val temperature = face(
            right = DialSettings(content = DialContent.TEMPERATURE),
            left = DialSettings(content = DialContent.DAY_OF_WEEK),
        )
        // Never written: this app cannot know the hand, and must not invent one.
        assertNull(DialState(configuration = temperature).previewHands(1, now, berlin))

        val written = ShownFace(3, emptySet(), listOf(5, 10, 28), listOf(null, HandAngles(84, 84), null))
        val stored = ShownFaceCodec.encode(written)
        val restored = DialState(configuration = temperature, shown = checkNotNull(ShownFaceCodec.decode(stored)))

        assertEquals(HandAngles(84, 84), restored.previewHands(1, now, berlin))
        assertNotNull(restored.previewHands(2, now, berlin))
    }

    @Test
    fun anUntouchedWatchShowsOnlyTheTime() {
        val state = DialState()

        assertEquals(HandAngles(100, 120), state.previewHands(0, now, berlin))
        assertNull(state.previewHands(1, now, berlin))
        assertNull(state.previewHands(2, now, berlin))
    }

    @Test
    fun twentyFourHourDialsAndTheManagedZoneAreFollowed() {
        val world = DialSettings(content = DialContent.WORLD_TIME, zone = "Asia/Tokyo")
        val state = DialState(
            configuration = face(right = DialSettings(content = DialContent.DATE), left = world)
                .copy(followPhone = false, timeZone = "America/New_York"),
            shown = ShownFace(faces = 3, twentyFourHourDials = setOf(2)),
        )

        // The watch runs on New York time (09:20) while the phone is in Berlin.
        assertEquals(HandAngles(280, 120), state.previewHands(0, now, berlin))
        // 28th of the month on 31 marks.
        assertEquals(HandAngles(313, 313), state.previewHands(1, now, berlin))
        // 23:20 on a dial that turns once a day.
        assertEquals(HandAngles(350, 350), state.previewHands(2, now, berlin))
    }

    @Test
    fun aTemporaryDisplayShowsItsOwnContentAndFixedHands() {
        val saved = face(
            right = DialSettings(content = DialContent.DAY_OF_WEEK),
            left = DialSettings(content = DialContent.DAY_OF_WEEK),
        )
        val tokyo = DialSettings(content = DialContent.WORLD_TIME, zone = "Asia/Tokyo")
        val state = DialState(
            configuration = saved,
            shown = ShownFace(
                faces = 3,
                modes = listOf(3, 1, 28),
                hands = listOf(HandAngles(90, 180), null, null),
                dials = listOf(DialSettings(), tokyo, saved.dials[2]),
            ),
        )

        assertEquals(HandAngles(90, 180), state.previewHands(0, now, berlin))
        assertEquals(HandAngles(340, 120), state.previewHands(1, now, berlin))
        assertEquals(HandAngles(308, 308), state.previewHands(2, now, berlin))
    }

    @Test
    fun restoreOnlyFallsBackToTimeForRemoteContentLikeTheWatchDoes() {
        val state = DialState(
            configuration = face(
                right = DialSettings(content = DialContent.TEMPERATURE),
                left = DialSettings(content = DialContent.DAY_OF_WEEK),
                mode = WatchFaceMode.RESTORE_ONLY,
            ),
        )

        // 15:20 on a twelve-hour subdial.
        assertEquals(HandAngles(100, 120), state.previewHands(1, now, berlin))
        assertEquals(HandAngles(308, 308), state.previewHands(2, now, berlin))
    }
}
