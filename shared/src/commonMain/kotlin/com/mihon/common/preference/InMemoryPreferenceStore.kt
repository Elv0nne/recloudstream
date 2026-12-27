package com.mihon.common.preference

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn

/**
 * Local-copy implementation of PreferenceStore mostly for test and preview purposes
 */
class InMemoryPreferenceStore(
    initialPreferences: Sequence<InMemoryPreference<*>> = sequenceOf(),
) : PreferenceStore {

    private val preferences: MutableMap<String, PreferenceData<*>> =
        initialPreferences.toList().associateByTo(mutableMapOf()) { it.key() }

    @Suppress("UNCHECKED_CAST")
    private fun <T> getOrCreate(key: String, defaultValue: T): PreferenceData<T> {
        val existing = preferences[key] as? InMemoryPreference<T>
        if (existing != null && existing.defaultValue() == defaultValue) {
            return existing
        }
        val initialData = existing?.takeIf { it.isSet() }?.get()
        return InMemoryPreference(key, initialData, defaultValue).also {
            preferences[key] = it
        }
    }

    override fun getString(key: String, defaultValue: String): PreferenceData<String> =
        getOrCreate(key, defaultValue)

    override fun getLong(key: String, defaultValue: Long): PreferenceData<Long> =
        getOrCreate(key, defaultValue)

    override fun getInt(key: String, defaultValue: Int): PreferenceData<Int> =
        getOrCreate(key, defaultValue)

    override fun getFloat(key: String, defaultValue: Float): PreferenceData<Float> =
        getOrCreate(key, defaultValue)

    override fun getBoolean(key: String, defaultValue: Boolean): PreferenceData<Boolean> =
        getOrCreate(key, defaultValue)

    override fun getStringSet(key: String, defaultValue: Set<String>): PreferenceData<Set<String>> =
        getOrCreate(key, defaultValue)

    override fun <T> getObjectFromString(
        key: String,
        defaultValue: T,
        serializer: (T) -> String,
        deserializer: (String) -> T,
    ): PreferenceData<T> = getOrCreate(key, defaultValue)

    override fun <T> getObjectFromInt(
        key: String,
        defaultValue: T,
        serializer: (T) -> Int,
        deserializer: (Int) -> T,
    ): PreferenceData<T> = getOrCreate(key, defaultValue)

    override fun <T> getObjectSetFromStringSet(
        key: String,
        defaultValue: Set<T>,
        serializer: (T) -> String,
        deserializer: (String) -> T?,
    ): PreferenceData<Set<T>> = getOrCreate(key, defaultValue)

    override fun getAll(): Map<String, *> {
        return preferences.toMap()
    }

    class InMemoryPreference<T>(
        private val key: String,
        private var data: T?,
        private val defaultValue: T,
    ) : PreferenceData<T> {
        private val stateFlow = MutableStateFlow(data ?: defaultValue)

        override fun key(): String = key

        override fun get(): T = data ?: defaultValue()

        override fun isSet(): Boolean = data != null

        override fun delete() {
            data = null
            stateFlow.value = defaultValue
        }

        override fun defaultValue(): T = defaultValue

        override fun changes(): Flow<T> = stateFlow.asStateFlow()

        override fun stateIn(scope: CoroutineScope): StateFlow<T> {
            return changes().stateIn(scope, SharingStarted.Eagerly, get())
        }

        override fun set(value: T) {
            data = value
            stateFlow.value = value
        }
    }
}
