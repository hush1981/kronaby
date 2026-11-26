package io.github.jonassjoh.kronaby.core.actions

/** Leases for our listener's call-sound hint only; never reconstructs aggregate hints from other apps. */
class CallSoundRequests {
    private var endpoint: Any? = null
    private var request: ((Boolean) -> Unit)? = null
    private val owners = mutableSetOf<Any>()
    var generation: Int = 0
        private set

    fun bind(endpoint: Any, request: (Boolean) -> Unit) {
        clear()
        generation++
        owners.clear()
        this.endpoint = endpoint
        this.request = request
    }

    fun unbind(endpoint: Any) {
        if (this.endpoint !== endpoint) return
        clear()
        generation++
        owners.clear()
        this.endpoint = null
        request = null
    }

    fun acquire(owner: Any): Boolean {
        if (owner in owners) return true
        val target = request ?: return false
        val first = owners.isEmpty()
        owners += owner
        return try {
            if (first) target(true)
            true
        } catch (_: Exception) {
            // A failed acknowledgement can follow an applied hint. Retain ownership if rollback is uncertain.
            try {
                if (first) target(false)
                owners -= owner
            } catch (_: Exception) {
                // Explicit Release or lifecycle cleanup can retry this idempotent removal.
            }
            false
        }
    }

    fun release(owner: Any): Boolean {
        if (owner !in owners) return true
        return try {
            if (owners.size == 1) request?.invoke(false)
            owners -= owner
            true
        } catch (_: Exception) {
            false
        }
    }

    /** A call ending invalidates polling immediately, even if clearing the platform request fails. */
    fun callEnded(): Boolean {
        generation++
        return clear()
    }

    fun clear(): Boolean = try {
        if (owners.isNotEmpty()) request?.invoke(false)
        owners.clear()
        true
    } catch (_: Exception) {
        false
    }
}
