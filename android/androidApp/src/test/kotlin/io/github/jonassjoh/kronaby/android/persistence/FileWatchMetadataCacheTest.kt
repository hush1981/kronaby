package io.github.jonassjoh.kronaby.android.persistence

import io.github.jonassjoh.kronaby.core.compatibility.IdentificationStatus
import io.github.jonassjoh.kronaby.core.compatibility.WatchIdentification
import io.github.jonassjoh.kronaby.core.connection.CachedWatchMetadata
import io.github.jonassjoh.kronaby.core.connection.WatchMetadataKey
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNull

class FileWatchMetadataCacheTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun cacheSurvivesNewInstanceAndDoesNotStoreDeviceAddress() = runBlocking {
        val directory = temporaryFolder.newFolder()
        FileWatchMetadataCache(directory).save(key, metadata)
        assertEquals(metadata, FileWatchMetadataCache(directory).load(key))
        val file = directory.listFiles()!!.single()
        assertFalse(file.name.contains(key.deviceKey))
        assertFalse(file.readText().contains(key.deviceKey))
    }

    @Test
    fun firmwareModelAndDeviceChangesMissCache() = runBlocking {
        val cache = FileWatchMetadataCache(temporaryFolder.newFolder())
        cache.save(key, metadata)
        assertNull(cache.load(key.copy(firmware = "new")))
        assertNull(cache.load(key.copy(model = "new")))
        assertNull(cache.load(key.copy(deviceKey = "another")))
    }

    @Test
    fun completeAndPartialIdentitiesSurviveNewInstanceAndInvalidIdentityIsRejected() = runBlocking {
        val directory = temporaryFolder.newFolder()
        val cache = FileWatchMetadataCache(directory)
        for (identity in listOf(
            WatchIdentification(1, 2, IdentificationStatus.REPORTED),
            WatchIdentification(status = IdentificationStatus.PARTIAL),
        )) {
            val identified = metadata.copy(identification = identity)
            cache.save(key, identified)
            assertEquals(identified, FileWatchMetadataCache(directory).load(key))
        }
        val file = directory.listFiles()!!.single()
        file.appendText("\nidentity.device_type=-1\n")
        assertFails { cache.load(key) }
        Unit
    }

    @Test
    fun clearRemovesSavedMetadata() = runBlocking {
        val cache = FileWatchMetadataCache(temporaryFolder.newFolder())
        cache.save(key, metadata)
        cache.clear()
        assertNull(cache.load(key))
    }

    @Test
    fun unknownSchemaIsIgnoredAndMalformedMapIsRejected() = runBlocking {
        val directory = temporaryFolder.newFolder()
        val cache = FileWatchMetadataCache(directory)
        cache.save(key, metadata)
        val file = directory.listFiles()!!.single()
        val valid = file.readText()
        file.writeText(valid.replace("schema=1", "schema=999"))
        assertNull(cache.load(key))
        file.writeText(valid + "\ncommand.-1=future\n")
        assertFails { cache.load(key) }
        Unit
    }

    private val key = WatchMetadataKey("02:00:00:00:00:01", "A1000-1600", "20170502.01")
    private val metadata =
        CachedWatchMetadata(mapOf(0 to "map_cmd", 72 to "vibrator_start"), mapOf(1L to "device_type"))
}
