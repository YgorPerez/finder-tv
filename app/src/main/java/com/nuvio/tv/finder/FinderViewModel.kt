package com.nuvio.tv.finder

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.finder.api.*
import com.nuvio.tv.finder.play.FinderPlayer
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
    private val home by lazy {
        val store = EntryPointAccessors.fromApplication(app, FinderEntryPoint::class.java).deviceStore()
        FinderHome(FinderApi.create(store.origin), store::deviceToken, store::save)
    }
    val state = MutableStateFlow<FinderState>(FinderState.Loading)

    init { load() }

    fun load(picker: FinderState.Picker? = null) {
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
                load()
            } catch (_: Exception) {
                state.value = FinderState.Failed
            }
        }
    }
}
