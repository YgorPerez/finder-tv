package com.nuvio.tv.finder

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.finder.api.*
import com.nuvio.tv.finder.play.FinderPlayer
import com.nuvio.tv.finder.watch.FinderTracking
import com.nuvio.tv.finder.watch.WatchDelivery
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

internal sealed interface FinderState {
    data object Loading : FinderState
    data object Failed : FinderState
    class Pairing(val code: PairCode) : FinderState
    class Picker(val casa: Household, val chosen: List<FinderProfile> = emptyList()) : FinderState
    class Home(val picker: Picker, val rows: List<Shelf>) : FinderState {
        /** Whoever was marked first chose the film; a group row's film carries its Sessão. */
        fun play(film: FinderFilm, player: FinderPlayer) = player.play(film, picker.chosen, film.session)
    }
}

internal class FinderViewModel(app: Application) : AndroidViewModel(app) {
    private val services by lazy { EntryPointAccessors.fromApplication(app, FinderEntryPoint::class.java) }
    private val home by lazy {
        val store = services.deviceStore()
        val api = FinderApi.create(store.origin)
        FinderHome(api, {
            store.deviceToken().also { WatchDelivery.connect(api, store.preferences, it) }
        }, { token ->
            store.save(token)
            WatchDelivery.connect(api, store.preferences, token)
        })
    }
    val state = MutableStateFlow<FinderState>(FinderState.Loading)

    init { load() }

    fun load(picker: FinderState.Picker? = null) {
        if (picker == null) FinderTracking.reset()
        state.value = FinderState.Loading
        viewModelScope.launch(Dispatchers.IO) {
            try {
                state.value = if (picker == null) {
                    val casa = home.open { state.value = FinderState.Pairing(it) }
                    if (com.nuvio.tv.BuildConfig.FLAVOR == "full") services.addons().ensureFinderStreams()
                    FinderState.Picker(casa)
                } else {
                    FinderState.Home(picker, home.rows(picker.chosen))
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Revoked) {
                viewModelScope.launch { load() }
            } catch (_: Exception) {
                state.value = FinderState.Failed
            }
        }
    }
}
