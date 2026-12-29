package com.mihon.common.preference

import kotlinx.collections.immutable.PersistentMap
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * Local-copy implementation of PreferenceStore mostly for test and preview purposes
 */
@OptIn(ExperimentalAtomicApi::class)
class InMemoryPreferenceStore(
    initialPreferences: Sequence<InMemoryPreference<*>> = sequenceOf(),
) : PreferenceStore {

    private val preferences = AtomicReference<PersistentMap<String, InMemoryPreference<*>>>(
        initialPreferences.toList().associateBy { it.key() }.toPersistentMap()
    )

    @Suppress("UNCHECKED_CAST")
    private fun <T> getOrCreate(key: String, defaultValue: T): PreferenceData<T> {
        while (true) {
            val current = preferences.load()
            val existing = current[key] as? InMemoryPreference<T>
            if (existing != null) {
                return if (sameDefaultValue(existing.defaultValue(), defaultValue)) {
                    existing
                } else {
                    InMemoryPreference(key, existing.rawState, defaultValue)
                }
            }
            val created = InMemoryPreference(key, null, defaultValue)
            if (preferences.compareAndSet(current, current.putting(key, created))) {
                return created
            }
        }
    }

    private fun sameDefaultValue(a: Any?, b: Any?): Boolean = when {
        a is Float && b is Float -> a == b || (a.isNaN() && b.isNaN())
        a is Double && b is Double -> a == b || (a.isNaN() && b.isNaN())
        else -> a == b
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
        return preferences.load()
    }

    class InMemoryPreference<T> internal constructor(
        private val key: String,
        internal val rawState: MutableStateFlow<T?>,
        private val defaultValue: T,
    ) : PreferenceData<T> {
        constructor(
            key: String,
            data: T?,
            defaultValue: T,
        ) : this(key, MutableStateFlow(data), defaultValue)

        override fun key(): String = key

        override fun get(): T = rawState.value ?: defaultValue()

        override fun isSet(): Boolean = rawState.value != null

        override fun delete() {
            rawState.value = null
        }

        override fun defaultValue(): T = defaultValue

        override fun changes(): Flow<T> =
            rawState.map { it ?: defaultValue }.distinctUntilChanged()

        override fun stateIn(scope: CoroutineScope): StateFlow<T> {
            return changes().stateIn(scope, SharingStarted.Eagerly, get())
        }

        override fun set(value: T) {
            rawState.value = value
        }
    }
}
