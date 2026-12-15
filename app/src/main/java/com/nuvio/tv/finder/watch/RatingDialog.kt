@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.finder.watch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.Text

@Composable
internal fun RatingDialog() {
    val question by FinderTracking.question.collectAsStateWithLifecycle()
    val (person, name) = question ?: return
    key(person) {
        val skip = { FinderTracking.answer(person, null) }
        Dialog(onDismissRequest = skip, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            val focus = remember { FocusRequester() }
            Column(
                Modifier.background(Color(0xFF211722), RoundedCornerShape(20.dp)).padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Text("Que nota $name dá?", fontSize = 24.sp, color = Color.White)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (score in 1..10) {
                        Button(
                            onClick = { FinderTracking.answer(person, score) },
                            modifier = Modifier.size(48.dp),
                            contentPadding = PaddingValues(0.dp)
                        ) { Text(score.toString(), fontSize = 18.sp) }
                    }
                }
                Button(onClick = skip, modifier = Modifier.focusRequester(focus)) { Text("Pular") }
            }
            LaunchedEffect(Unit) { focus.requestFocus() }
        }
    }
}
