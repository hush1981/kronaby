package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.MorseTime
import io.github.jonassjoh.kronaby.core.protocol.VibrationPattern
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MorseTimeTest {
    private fun code(digit: Int) = MorseTime.digit(digit, 100).filterIndexed { index, _ -> index % 2 == 0 }
        .joinToString("") { if (it == 300) "-" else "." }

    @Test
    fun digitsFollowTheMorseAlphabet() {
        assertEquals(
            listOf("-----", ".----", "..---", "...--", "....-", ".....", "-....", "--...", "---..", "----."),
            (0..9).map(::code),
        )
    }

    @Test
    fun everyDigitIsAPatternTheWatchAccepts() {
        val patterns = MorseTime.patterns(9, 5)
        assertEquals(4, patterns.size)
        assertEquals(listOf("-----", "----.", "-----", "....."), listOf(0, 9, 0, 5).map(::code))
        assertEquals(MorseTime.digit(9), patterns[1])
        for (dot in listOf(MorseTime.DOT_MILLIS.first, MorseTime.DOT_MILLIS.last)) {
            assertTrue((0..9).all { VibrationPattern.valid(MorseTime.digit(it, dot)) })
        }
    }

    @Test
    fun theChimePlaysTheHourWithoutALeadingZero() {
        assertEquals(listOf(MorseTime.digit(8)), MorseTime.hourPatterns(8))
        assertEquals(listOf(MorseTime.digit(1), MorseTime.digit(4)), MorseTime.hourPatterns(14))
        assertEquals(listOf(MorseTime.digit(0)), MorseTime.hourPatterns(0))
        assertEquals(listOf(MorseTime.digit(2), MorseTime.digit(0)), MorseTime.hourPatterns(20))
    }
}
