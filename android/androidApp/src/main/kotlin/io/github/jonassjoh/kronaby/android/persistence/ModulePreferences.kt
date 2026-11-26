package io.github.jonassjoh.kronaby.android.persistence

/** Typed primitives only; modules own their keys, defaults and codecs. */
interface ModulePreferences {
    fun boolean(key: String, default: Boolean = false): Boolean
    fun integer(key: String, default: Int = 0): Int
    fun string(key: String, default: String = ""): String
    fun edit(durable: Boolean = false, write: ModuleConfiguration)
}

interface ModulePreferenceWriter {
    fun boolean(key: String, value: Boolean)
    fun integer(key: String, value: Int)
    fun string(key: String, value: String)
}

fun interface ModuleConfiguration {
    fun writeTo(writer: ModulePreferenceWriter)
}
