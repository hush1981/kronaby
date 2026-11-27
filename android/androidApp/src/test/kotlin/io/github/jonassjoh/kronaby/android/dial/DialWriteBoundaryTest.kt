package io.github.jonassjoh.kronaby.android.dial

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The dial lock is enforced only in DialWriter, so no other production code may send dial packets. */
class DialWriteBoundaryTest {
    @Test
    fun onlyDialWriterSendsDialPackets() {
        val roots = listOf(File("src/main/kotlin"), File("../shared/src/commonMain/kotlin"))
        assertTrue(roots.all(File::isDirectory), "Run from the androidApp module directory")
        val dialPacket = Regex("""send\(\s*WatchCommand\.(DEFAULT_COMPLICATIONS|REMOTE_DATA)\b""")
        val encoders = "defaultDials|remoteDials|remoteHandAngles|mainRemoteDisplay|normalTimeDisplay"
        val dialEncoder = Regex("""WatchProtocol(\.|::)($encoders)\b""")
        val senders = roots.flatMap { root -> root.walkTopDown().filter { it.extension == "kt" }.toList() }
            .filter { file ->
                val text = file.readText()
                dialPacket.containsMatchIn(text) || dialEncoder.containsMatchIn(text)
            }
            .map { it.name }
            .toSet()
        assertEquals(setOf("DialWriter.kt"), senders)
    }
}
