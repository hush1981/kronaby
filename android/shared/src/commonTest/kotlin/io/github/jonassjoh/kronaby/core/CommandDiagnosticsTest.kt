package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.connection.CommandDiagnostics
import kotlin.test.Test
import kotlin.test.assertEquals

class CommandDiagnosticsTest {
    @Test
    fun listsEveryIdInOrderAndKeepsLinesBounded() {
        val commands = (20 downTo 1).associateWith { "command_$it" }
        val lines = CommandDiagnostics.lines(commands)
        assertEquals(3, lines.size)
        assertEquals("Commands: " + (1..8).joinToString { "$it=command_$it" }, lines.first())
        assertEquals((1..20).map { "$it=command_$it" }, lines.flatMap { it.removePrefix("Commands: ").split(", ") })
    }

    @Test
    fun commandNamesCannotInjectLogLines() {
        assertEquals(listOf("Commands: 1=unknown_command"), CommandDiagnostics.lines(mapOf(1 to "unknown\n_command")))
    }
}
