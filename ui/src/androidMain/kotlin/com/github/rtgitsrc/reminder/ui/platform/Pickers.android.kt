package com.github.rtgitsrc.reminder.ui.platform

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
actual fun rememberCreateYamlLauncher(onResult: (String?) -> Unit): (String) -> Unit {
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/yaml"),
        onResult = { uri: Uri? -> onResult(uri?.toString()) },
    )
    return remember(launcher) {
        { suggestedName: String -> launcher.launch(suggestedName) }
    }
}

@Composable
actual fun rememberOpenYamlLauncher(onResult: (String?) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri: Uri? -> onResult(uri?.toString()) },
    )
    return remember(launcher) {
        {
            launcher.launch(
                arrayOf(
                    "application/yaml",
                    "application/x-yaml",
                    "text/*",
                    "application/octet-stream",
                ),
            )
        }
    }
}
