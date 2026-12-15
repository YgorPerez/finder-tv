package com.nuvio.tv.finder.api

import dagger.BindsOptionalOf
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class FinderApiModule {
    /** The pairing (#1814) binds the session; until it does, playback runs without the Casa. */
    @BindsOptionalOf
    abstract fun deviceSession(): FinderDeviceSession
}
