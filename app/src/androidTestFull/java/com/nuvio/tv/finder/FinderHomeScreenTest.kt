package com.nuvio.tv.finder

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nuvio.tv.finder.api.Avatar
import com.nuvio.tv.finder.api.FinderFilm
import com.nuvio.tv.finder.api.FinderProfile
import com.nuvio.tv.finder.api.Household
import com.nuvio.tv.finder.api.PlaybackProfile
import com.nuvio.tv.finder.api.Shelf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinderHomeScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun headerShowsFinderAndSelectedViewersInOrder() {
        val playback = PlaybackProfile("ja", "en", "pt-BR", true, "large", "yellow")
        val people = (1..2).map { FinderProfile("p$it", "Pessoa $it", Avatar("P", 1), playback) }
        val picker = FinderState.Picker(Household("Casa", people), people.reversed())
        val rows = listOf(Shelf("Novos", listOf(FinderFilm("tt1234567", "Filme", 2026))))

        compose.setContent { FinderHomeScreen(FinderState.Home(picker, rows)) {} }

        compose.onNodeWithContentDescription("Finder").assertIsDisplayed()
        compose.onNodeWithText("Pessoa 2 · Pessoa 1").assertIsDisplayed()
    }
}
