@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.finder

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.rememberNavController
import androidx.tv.material3.*
import coil3.compose.AsyncImage
import com.nuvio.tv.R
import com.nuvio.tv.finder.api.FinderFilm
import com.nuvio.tv.finder.api.PairCode
import com.nuvio.tv.finder.play.FinderPlayer
import com.nuvio.tv.finder.play.FinderPlayback
import com.nuvio.tv.finder.play.FinderPlayRoutes
import androidx.navigation.NavController
import com.nuvio.tv.finder.watch.FinderTracking
import com.nuvio.tv.finder.watch.RatingDialog
import com.nuvio.tv.ui.components.BrandWordmark
import com.nuvio.tv.ui.navigation.LocalNavViewModelStoreOwner
import com.nuvio.tv.ui.navigation.NuvioNavHost
import com.nuvio.tv.ui.navigation.Screen
import com.nuvio.tv.ui.navigation.rememberNavSessionViewModelStoreOwner

private val velvet = Color(0xFF991B43)
private val avatars = listOf(0xFF98234C, 0xFF146664, 0xFF60459B, 0xFF945019, 0xFF32599C, 0xFF476635)

@Composable
internal fun FinderNavigation(launch: Int) {
    val nav = rememberNavController()
    val owner = rememberNavSessionViewModelStoreOwner(nav)
    DisposableEffect(nav) {
        val listener = NavController.OnDestinationChangedListener { _, destination, args ->
            val id = when (destination.route) {
                Screen.Detail.route -> args?.getString("itemId")
                Screen.Stream.route, Screen.Player.route -> args?.getString("contentId")
                else -> null
            }
            FinderPlayback.destination(id)
        }
        nav.addOnDestinationChangedListener(listener)
        onDispose {
            nav.removeOnDestinationChangedListener(listener)
            FinderPlayback.end()
        }
    }
    LaunchedEffect(nav) {
        FinderPlayRoutes.routes.collect { nav.navigate(it) }
    }
    var current by remember { mutableIntStateOf(launch) }
    LaunchedEffect(launch) {
        if (current != launch) {
            FinderTracking.reset()
            current = launch
            nav.navigate(Screen.Home.route) { popUpTo(nav.graph.id) }
        }
    }
    CompositionLocalProvider(LocalNavViewModelStoreOwner provides owner) {
        NuvioNavHost(nav)
        RatingDialog()
    }
}

@Composable
internal fun FinderScreen(player: FinderPlayer) {
    val model: FinderViewModel = viewModel()
    val state by model.state.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(Color(0xFF150F16)), contentAlignment = Alignment.Center) {
        when (val screen = state) {
            FinderState.Loading -> Text("Preparando o Finder…", color = Color.White)
            FinderState.Failed -> Retry("Não foi possível conectar ao Finder.") { model.load() }
            is FinderState.Pairing -> Pairing(screen.code)
            is FinderState.Picker -> if (screen.casa.profiles.isEmpty()) {
                Retry("Esta Casa ainda não tem perfis.") { model.load() }
            } else {
                Picker(screen) { model.load(it) }
            }
            is FinderState.Home -> {
                DisposableEffect(player) { onDispose { player.cancelPending() } }
                BackHandler { model.state.value = screen.picker }
                FinderHomeScreen(screen) {
                    screen.play(it, player)
                }
            }
        }
    }
}

@Composable
private fun Retry(message: String, retry: () -> Unit) {
    val focus = remember { FocusRequester() }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text(message, color = Color.White)
        Button(onClick = retry, modifier = Modifier.focusRequester(focus)) { Text("Tentar novamente") }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
private fun Pairing(code: PairCode) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(40.dp)) {
        AsyncImage(
            model = remember(code) { code.qrSvg.toByteArray() },
            contentDescription = "QR Code para conectar a TV",
            modifier = Modifier.size(224.dp).background(Color.White).padding(12.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Conecte a TV à sua Casa", color = Color.White, fontSize = 28.sp)
            Text("Leia o QR Code com o celular ou acesse", color = Color.LightGray)
            Text(code.url.substringBefore('?').removePrefix("https://"), color = Color.White, fontSize = 21.sp)
            Text("Digite o código e confirme a Casa.", color = Color.LightGray)
            Text(code.code.chunked(4).joinToString(" "), color = Color.White, fontSize = 40.sp)
        }
    }
}

@Composable
private fun FinderCard(onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Card(
        onClick = onClick,
        border = CardDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = RoundedCornerShape(8.dp))
        ),
        content = content
    )
}

@Composable
private fun Picker(screen: FinderState.Picker, submit: (FinderState.Picker) -> Unit) {
    var chosen by remember(screen) { mutableStateOf(screen.chosen) }
    var quality by remember { mutableStateOf(false) }
    if (quality) {
        FinderQuality { quality = false }
        return
    }
    val focus = remember { FocusRequester() }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text(screen.casa.name, color = Color.LightGray)
        Text("Quem está assistindo?", color = Color.White, fontSize = 32.sp)
        Text("Use OK para marcar uma ou mais pessoas.", color = Color.LightGray)
        LazyRow(
            modifier = Modifier.focusRequester(focus).focusRestorer().focusGroup(),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(screen.casa.profiles, key = { it.person }) { profile ->
                val selected = profile in chosen
                FinderCard(onClick = { chosen = if (selected) chosen - profile else chosen + profile }) {
                    Column(
                        Modifier.width(118.dp).background(if (selected) velvet else Color(0xFF302732)).padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val color = avatars.getOrElse(profile.avatar.color - 1) { avatars.first() }
                        Box(Modifier.size(56.dp).background(Color(color), CircleShape), contentAlignment = Alignment.Center) {
                            Text(profile.avatar.initial, color = Color.White, fontSize = 26.sp)
                        }
                        Text(profile.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (selected) "✓ Marcado" else "Marcar", color = Color.White, fontSize = 13.sp)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Button(enabled = chosen.isNotEmpty(), onClick = { submit(FinderState.Picker(screen.casa, chosen)) }) {
                Text("Continuar (${chosen.size})")
            }
            Button(onClick = { quality = true }) { Text("Qualidade nesta TV") }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
internal fun FinderHomeScreen(screen: FinderState.Home, play: (FinderFilm) -> Unit) {
    val focus = remember { FocusRequester() }
    LazyColumn(
        modifier = Modifier.fillMaxSize().focusRequester(focus).focusGroup(),
        contentPadding = PaddingValues(vertical = 26.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp).padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BrandWordmark(
                    modifier = Modifier.height(35.dp),
                    contentDescription = stringResource(R.string.app_name)
                )
                Text(
                    screen.picker.chosen.joinToString(" · ") { it.name },
                    color = Color.LightGray
                )
            }
        }
        if (screen.rows.isEmpty()) item {
            Text("Ainda não há filmes para mostrar.", Modifier.padding(start = 40.dp), color = Color.White)
        }
        items(screen.rows) { row ->
            Text(row.title, Modifier.padding(start = 40.dp), fontSize = 21.sp, color = Color.White)
            if (row.films.isEmpty()) {
                Text("Nenhum filme para o grupo.", Modifier.padding(horizontal = 40.dp, vertical = 12.dp), color = Color.LightGray)
            }
            LazyRow(
                modifier = Modifier.focusRestorer().focusGroup(),
                contentPadding = PaddingValues(horizontal = 40.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(row.films) { film ->
                    FinderCard(onClick = { play(film) }) {
                        Column(Modifier.width(120.dp).background(Color(0xFF302732))) {
                            AsyncImage(model = film.poster, contentDescription = null, contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(172.dp))
                            Text(film.title, Modifier.padding(8.dp), color = Color.White, fontSize = 14.sp,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}
