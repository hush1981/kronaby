package io.github.jonassjoh.kronaby.android.modules

import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.ModulePreferenceWriter
import io.github.jonassjoh.kronaby.android.persistence.ModulePreferences
import kotlin.test.assertTrue

internal class FeatureMemory : ModulePreferences {
    val values = mutableMapOf<String, Any>()
    var fail = false
    var writes = 0
    override fun boolean(key: String, default: Boolean) = values[key] as? Boolean ?: default
    override fun integer(key: String, default: Int) = values[key] as? Int ?: default
    override fun string(key: String, default: String) = values[key] as? String ?: default
    override fun edit(durable: Boolean, write: ModuleConfiguration) {
        assertTrue(durable)
        if (fail) error("Storage failed")
        val pending = mutableMapOf<String, Any>()
        write.writeTo(object : ModulePreferenceWriter {
            override fun boolean(key: String, value: Boolean) {
                pending[key] = value
            }
            override fun integer(key: String, value: Int) {
                pending[key] = value
            }
            override fun string(key: String, value: String) {
                pending[key] = value
            }
        })
        writes++
        values.putAll(pending)
    }
}
