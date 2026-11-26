package io.github.jonassjoh.kronaby.android.health

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.health.connect.HealthConnectException
import android.health.connect.HealthConnectManager
import android.health.connect.HealthPermissions
import android.health.connect.InsertRecordsResponse
import android.health.connect.datatypes.Device
import android.health.connect.datatypes.Metadata
import android.health.connect.datatypes.StepsRecord
import android.os.Build
import android.os.OutcomeReceiver
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Framework Health Connect only (Android 14+). Older APK-provider integration is not enabled. */
class AndroidHealthSteps(private val context: Context) {
    fun available(): Boolean = Build.VERSION.SDK_INT >= 34 &&
        context.getSystemService(HealthConnectManager::class.java) != null

    fun permitted(): Boolean = available() && ContextCompat.checkSelfPermission(context, WRITE_STEPS) ==
        PackageManager.PERMISSION_GRANTED

    suspend fun write(plan: HealthStepsPlan) {
        check(permitted())
        if (Build.VERSION.SDK_INT >= 34) writeFramework(plan) else error("Health Connect unavailable")
    }

    @RequiresApi(34)
    @SuppressLint("MissingPermission") // Checked immediately before writing; revocation is handled as a failed request.
    private suspend fun writeFramework(plan: HealthStepsPlan) {
        val manager = checkNotNull(context.getSystemService(HealthConnectManager::class.java))
        val metadata = Metadata.Builder()
            .setDevice(Device.Builder().setType(Device.DEVICE_TYPE_WATCH).build())
            .setRecordingMethod(Metadata.RECORDING_METHOD_AUTOMATICALLY_RECORDED)
            .setClientRecordId(plan.clientId).setClientRecordVersion(plan.version).build()
        val record = StepsRecord.Builder(metadata, plan.start, plan.end, plan.count)
            .setStartZoneOffset(plan.startOffset).setEndZoneOffset(plan.endOffset).build()
        suspendCancellableCoroutine<Unit> { continuation ->
            manager.insertRecords(
                listOf(record),
                ContextCompat.getMainExecutor(context),
                object : OutcomeReceiver<InsertRecordsResponse, HealthConnectException> {
                    override fun onResult(result: InsertRecordsResponse) {
                        if (continuation.isActive) continuation.resume(Unit)
                    }

                    override fun onError(error: HealthConnectException) {
                        if (continuation.isActive) continuation.resumeWithException(error)
                    }
                },
            )
        }
    }

    companion object {
        @SuppressLint("InlinedApi") // Safe inlined permission name; health requests and services are gated on API 34.
        const val WRITE_STEPS = HealthPermissions.WRITE_STEPS
    }
}
