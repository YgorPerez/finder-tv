package com.nuvio.tv.finder

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.core.profile.ProtectedProfilePreferences
import com.nuvio.tv.finder.api.*
import com.nuvio.tv.finder.watch.FinderTracking
import com.nuvio.tv.finder.watch.WatchDelivery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

internal sealed interface FinderState {
    data object Loading : FinderState
    data object Failed : FinderState
    class Pairing(val code: PairCode) : FinderState
    class Picker(val casa: Household, val chosen: List<FinderProfile> = emptyList()) : FinderState
    class Home(val picker: Picker, val rows: List<Shelf>) : FinderState
}

internal class FinderViewModel(app: Application) : AndroidViewModel(app) {
    // One encrypted slot per installation, independent of Nuvio's local profile ids.
    private val home by lazy {
        val origin = BuildConfig.FINDER_ORIGIN
        val store = ProtectedProfilePreferences(app, "finder_device", "finder_device_$origin")
        val api = FinderApi.create(origin)
        FinderHome(api, {
            store.read(0).also { WatchDelivery.connect(api, store, it) }
        }, { token ->
            store.write(0, token)
            WatchDelivery.connect(api, store, token)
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
                    FinderState.Picker(home.open { state.value = FinderState.Pairing(it) })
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
