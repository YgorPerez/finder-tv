@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.finder

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.*
import com.nuvio.tv.finder.play.FinderQualityPreference
import com.nuvio.tv.finder.play.FinderQualitySettings

@Composable
internal fun FinderQuality(close: () -> Unit) {
    val context = LocalContext.current
    val settings = remember(context) { FinderQualitySettings(context.applicationContext) }
    var value by remember { mutableStateOf(settings.read()) }
    val focus = remember { FocusRequester() }
    fun update(next: FinderQualityPreference) {
        settings.write(next)
        value = next
    }

    BackHandler(onBack = close)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text("Qualidade nesta TV", color = Color.White, fontSize = 32.sp)
        Text("Use OK para mudar. Vale para todos os perfis na próxima reprodução.", color = Color.LightGray)
        Button(modifier = Modifier.focusRequester(focus), onClick = {
            update(value.copy(maxResolution = if (value.maxResolution == 2160) 1080 else 2160))
        }) { Text("Resolução máxima • ${if (value.maxResolution == 2160) "4K" else "1080p"}") }
        Button(onClick = { update(value.copy(hdr = !value.hdr)) }) {
            Text("HDR • ${if (value.hdr) "Ativado" else "Desativado"}")
        }
        Button(onClick = {
            val sizes = listOf(0.0, 2.0, 5.0, 10.0, 20.0, 40.0, 80.0)
            update(value.copy(maxSizeGb = sizes[(sizes.indexOf(value.maxSizeGb) + 1) % sizes.size]))
        }) {
            Text("Tamanho máximo • ${if (value.maxSizeGb == 0.0) "Sem limite" else "${value.maxSizeGb.toInt()} GB"}")
        }
        Button(onClick = close) { Text("Voltar") }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}
