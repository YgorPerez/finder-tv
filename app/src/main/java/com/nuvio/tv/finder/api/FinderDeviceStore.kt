package com.nuvio.tv.finder.api

import android.content.Context
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.core.profile.ProtectedProfilePreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The pairing's device grant (#1814): one encrypted slot per installation, independent of Nuvio's
 * local profile ids. The home pairs and revokes through it; playback reads it for `/api/tv/debrid`
 * and `/api/tv/hoje`.
 */
@Singleton
class FinderDeviceStore @Inject constructor(@ApplicationContext context: Context) : FinderDeviceSession {
    override val origin: String = BuildConfig.FINDER_ORIGIN
    private val store = ProtectedProfilePreferences(context, "finder_device", "finder_device_$origin")

    override fun deviceToken(): String? = store.read(0)

    fun save(token: String?) {
        store.write(0, token)
    }
}
