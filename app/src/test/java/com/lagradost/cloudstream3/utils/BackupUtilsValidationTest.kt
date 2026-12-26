package com.lagradost.cloudstream3.utils

import com.lagradost.cloudstream3.utils.BackupUtils.hasAnyData
import com.lagradost.cloudstream3.utils.BackupUtils.isTransferable
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupUtilsValidationTest {

    private fun emptyVars() = BackupUtils.BackupVars(
        bool = emptyMap(),
        int = emptyMap(),
        string = emptyMap(),
        float = emptyMap(),
        long = emptyMap(),
        stringSet = emptyMap(),
    )

    @Test
    fun hasAnyDataReturnsFalseWhenAllMapsAreNullOrEmpty() {
        val allNull = BackupUtils.BackupFile(
            datastore = BackupUtils.BackupVars(null, null, null, null, null, null),
            settings = BackupUtils.BackupVars(null, null, null, null, null, null),
        )
        val allEmpty = BackupUtils.BackupFile(
            datastore = emptyVars(),
            settings = emptyVars(),
        )
        assertFalse(allNull.hasAnyData())
        assertFalse(allEmpty.hasAnyData())
    }

    @Test
    fun hasAnyDataReturnsTrueWhenDatastoreOrSettingsContainsEntries() {
        val withSettings = BackupUtils.BackupFile(
            datastore = emptyVars(),
            settings = emptyVars().copy(bool = mapOf("some_pref" to true)),
        )
        val withDatastore = BackupUtils.BackupFile(
            datastore = emptyVars().copy(string = mapOf("resume_key" to "val")),
            settings = emptyVars(),
        )
        assertTrue(withSettings.hasAnyData())
        assertTrue(withDatastore.hasAnyData())
    }

    @Test
    fun isTransferableExcludesSensitiveAndLocalPathKeys() {
        assertFalse("anilist_token".isTransferable())
        assertFalse("mal_refresh_token".isTransferable())
        assertFalse("biometric_key".isTransferable())
        assertFalse("download_path_key".isTransferable())
        assertTrue("player_preferred_quality".isTransferable())
    }
}
