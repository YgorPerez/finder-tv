package com.nuvio.tv.finder.api

import com.nuvio.tv.finder.play.FinderAutoplayPlayer
import com.nuvio.tv.finder.play.FinderPlayer
import dagger.Binds
import dagger.Module
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class FinderApiModule {
    @Binds
    abstract fun deviceSession(store: FinderDeviceStore): FinderDeviceSession

    @Binds
    abstract fun player(player: FinderAutoplayPlayer): FinderPlayer
}

/** For the home's composable and its plain view model, which Hilt does not construct. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface FinderEntryPoint {
    fun deviceStore(): FinderDeviceStore
    fun addons(): com.nuvio.tv.domain.repository.AddonRepository
    fun player(): FinderPlayer
}
