package com.mihon.common.preference

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class AndroidPreferenceStore(private val sharedPreferences: SharedPreferences) :
    PreferenceStore,
    SharedPreferences.OnSharedPreferenceChangeListener {
    constructor(context: Context) : this(PreferenceManager.getDefaultSharedPreferences(context))

    private val _keyFlow = MutableSharedFlow<String?>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    internal val keyFlow: Flow<String?> = _keyFlow.asSharedFlow()

    init {
        sharedPreferences.registerOnSharedPreferenceChangeListener(this)
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        _keyFlow.tryEmit(key)
    }

    internal fun notifyKeyChanged(key: String) {
        _keyFlow.tryEmit(key)
    }

    override fun getString(key: String, defaultValue: String): PreferenceData<String> {
        return AndroidPreference.StringPrimitive(sharedPreferences, this, key, defaultValue)
    }

    override fun getLong(key: String, defaultValue: Long): PreferenceData<Long> {
        return AndroidPreference.LongPrimitive(sharedPreferences, this, key, defaultValue)
    }

    override fun getInt(key: String, defaultValue: Int): PreferenceData<Int> {
        return AndroidPreference.IntPrimitive(sharedPreferences, this, key, defaultValue)
    }

    override fun getFloat(key: String, defaultValue: Float): PreferenceData<Float> {
        return AndroidPreference.FloatPrimitive(sharedPreferences, this, key, defaultValue)
    }

    override fun getBoolean(key: String, defaultValue: Boolean): PreferenceData<Boolean> {
        return AndroidPreference.BooleanPrimitive(sharedPreferences, this, key, defaultValue)
    }

    override fun getStringSet(key: String, defaultValue: Set<String>): PreferenceData<Set<String>> {
        return AndroidPreference.StringSetPrimitive(sharedPreferences, this, key, defaultValue)
    }

    override fun <T> getObjectFromString(
        key: String,
        defaultValue: T,
        serializer: (T) -> String,
        deserializer: (String) -> T,
    ): PreferenceData<T> {
        return AndroidPreference.ObjectAsString(
            preferences = sharedPreferences,
            store = this,
            key = key,
            defaultValue = defaultValue,
            serializer = serializer,
            deserializer = deserializer,
        )
    }

    override fun <T> getObjectFromInt(
        key: String,
        defaultValue: T,
        serializer: (T) -> Int,
        deserializer: (Int) -> T,
    ): PreferenceData<T> {
        return AndroidPreference.ObjectAsInt(
            preferences = sharedPreferences,
            store = this,
            key = key,
            defaultValue = defaultValue,
            serializer = serializer,
            deserializer = deserializer,
        )
    }

    override fun <T> getObjectSetFromStringSet(
        key: String,
        defaultValue: Set<T>,
        serializer: (T) -> String,
        deserializer: (String) -> T?,
    ): PreferenceData<Set<T>> {
        return AndroidPreference.ObjectSetAsStringSet(
            preferences = sharedPreferences,
            store = this,
            key = key,
            defaultValue = defaultValue,
            serializer = serializer,
            deserializer = deserializer,
        )
    }

    override fun getAll(): Map<String, *> {
        return sharedPreferences.all ?: emptyMap<String, Any>()
    }
}