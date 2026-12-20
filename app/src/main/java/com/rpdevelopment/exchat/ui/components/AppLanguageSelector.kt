package com.rpdevelopment.exchat.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.rpdevelopment.exchat.R
import com.rpdevelopment.exchat.ui.AppLanguage

@Composable
fun AppLanguageSelector(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    val languageLabel = if (AppLanguage.currentTag(context) == AppLanguage.RUSSIAN) {
        stringResource(R.string.language_russian)
    } else {
        stringResource(R.string.language_english)
    }

    Box(modifier = modifier) {
        OutlinedButton(onClick = { expanded = true }) {
            Text(stringResource(R.string.language_label, languageLabel))
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.language_english)) },
                onClick = {
                    expanded = false
                    AppLanguage.set(context, AppLanguage.ENGLISH)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.language_russian)) },
                onClick = {
                    expanded = false
                    AppLanguage.set(context, AppLanguage.RUSSIAN)
                },
            )
        }
    }
}
