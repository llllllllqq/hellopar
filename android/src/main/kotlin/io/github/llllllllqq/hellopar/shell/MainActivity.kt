// SPDX-License-Identifier: GPL-2.0-or-later
package io.github.llllllllqq.hellopar.shell

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.llllllllqq.hellopar.native.Par2Native

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HelloParTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val model: MainViewModel = viewModel()
                    val state by model.state.collectAsState()
                    MainScreen(
                        state = state,
                        onPrepare = model::prepareDemo,
                        onCreate = model::create,
                        onVerify = model::verify,
                        onCorrupt = model::corrupt,
                        onRepair = model::repair,
                        onCancel = model::cancel,
                    )
                }
            }
        }
    }
}

@Composable
private fun HelloParTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(),
        content = content,
    )
}

@Composable
private fun MainScreen(
    state: UiState,
    onPrepare: () -> Unit,
    onCreate: () -> Unit,
    onVerify: () -> Unit,
    onCorrupt: () -> Unit,
    onRepair: () -> Unit,
    onCancel: () -> Unit,
) {
    val version = remember {
        runCatching { Par2Native.version() }
            .getOrElse { "native unavailable: ${it.message ?: it::class.simpleName}" }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("HelloPar", style = MaterialTheme.typography.headlineMedium)
        Text("M1 · 64 MB demo set", style = MaterialTheme.typography.bodyMedium)
        Text(version, style = MaterialTheme.typography.labelSmall)

        LinearProgressIndicator(
            progress = { state.percent / 100f },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = "${state.phase} · ${state.percent}%",
            style = MaterialTheme.typography.labelMedium,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onPrepare,
                enabled = !state.busy && !state.prepared,
            ) { Text("Prepare 64 MB") }
            Button(
                onClick = onCreate,
                enabled = !state.busy && state.prepared,
            ) { Text("Create") }
            OutlinedButton(
                onClick = onVerify,
                enabled = !state.busy && state.hasPar2,
            ) { Text("Verify") }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onCorrupt,
                enabled = !state.busy && state.hasPar2,
            ) { Text("Corrupt byte") }
            Button(
                onClick = onRepair,
                enabled = !state.busy && state.hasPar2,
            ) { Text("Repair") }
            OutlinedButton(
                onClick = onCancel,
                enabled = state.busy,
            ) { Text("Cancel") }
        }

        if (state.summary.isNotEmpty()) {
            Text(state.summary, style = MaterialTheme.typography.bodySmall)
        }
        if (state.result.isNotEmpty()) {
            Text(state.result, style = MaterialTheme.typography.bodyMedium)
        }

        Text("log", style = MaterialTheme.typography.labelMedium)
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (state.logs.isEmpty()) {
                item { Text("No operations yet.", style = MaterialTheme.typography.bodySmall) }
            }
            items(state.logs) { line ->
                Text(
                    text = line,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                )
            }
        }
    }
}
