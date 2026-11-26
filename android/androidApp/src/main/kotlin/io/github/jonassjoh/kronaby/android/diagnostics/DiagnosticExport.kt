package io.github.jonassjoh.kronaby.android.diagnostics

import java.io.IOException
import java.io.OutputStream

/** Opens once, writes a UTF-8 snapshot and closes before reporting success. */
internal fun writeDiagnosticText(text: String, openDestination: () -> OutputStream?) {
    val stream = openDestination() ?: throw IOException("Document provider returned no output stream")
    stream.bufferedWriter(Charsets.UTF_8).use { it.write(text) }
}
