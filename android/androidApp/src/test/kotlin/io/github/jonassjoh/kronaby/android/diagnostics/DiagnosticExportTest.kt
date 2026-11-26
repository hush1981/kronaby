package io.github.jonassjoh.kronaby.android.diagnostics

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DiagnosticExportTest {
    @Test
    fun writesUtf8SnapshotAndClosesStream() {
        var closed = false
        val stream = object : ByteArrayOutputStream() {
            override fun close() {
                closed = true
                super.close()
            }
        }
        val text = "Watch ready\nÅäö — diagnostics\n"
        writeDiagnosticText(text) { stream }
        assertEquals(text, stream.toByteArray().toString(Charsets.UTF_8))
        assertTrue(closed)
    }

    @Test
    fun unavailableProviderFailsInsteadOfReportingSuccess() {
        assertFailsWith<IOException> { writeDiagnosticText("test") { null } }
    }

    @Test
    fun writeFailureIsPropagated() {
        val stream = object : OutputStream() {
            override fun write(value: Int): Unit = throw IOException("Injected write failure")
        }
        assertFailsWith<IOException> { writeDiagnosticText("test") { stream } }
    }
}
