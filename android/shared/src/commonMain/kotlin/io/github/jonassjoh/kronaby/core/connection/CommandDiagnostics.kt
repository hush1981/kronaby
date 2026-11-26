package io.github.jonassjoh.kronaby.core.connection

object CommandDiagnostics {
    fun lines(commands: Map<Int, String>): List<String> =
        commands.toSortedMap().entries.chunked(COMMANDS_PER_LINE).map { entries ->
            "Commands: " + entries.joinToString { (id, name) ->
                "$id=${name.filter { it.isLetterOrDigit() || it == '_' }.take(COMMAND_NAME_LIMIT)}"
            }
        }

    private const val COMMANDS_PER_LINE = 8
    private const val COMMAND_NAME_LIMIT = 64
}
