package com.nuvio.tv.finder.play

import androidx.navigation.NavController
import com.nuvio.tv.finder.api.FinderFilm
import com.nuvio.tv.finder.api.FinderProfile
import com.nuvio.tv.ui.navigation.Screen

fun interface FinderPlayer {
    fun play(film: FinderFilm, profiles: List<FinderProfile>)
}

internal class StreamScreenPlayer(private val nav: NavController) : FinderPlayer {
    override fun play(film: FinderFilm, profiles: List<FinderProfile>) {
        nav.navigate(Screen.Stream.createRoute(
            videoId = film.id,
            contentId = film.id,
            contentType = "movie",
            title = film.title,
            contentName = film.title,
            year = film.year?.toString(),
            poster = film.poster,
            manualSelection = true
        )) { launchSingleTop = true }
    }
}
