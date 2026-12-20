package com.rpdevelopment.exchat.views.auth

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.rpdevelopment.exchat.ui.AppLanguage
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.rpdevelopment.exchat.ui.Main
import com.rpdevelopment.exchat.ui.theme.EXChatTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class ActivityLogin : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EXChatTheme {
                Main(initialChatId = intent.getStringExtra("recipientUid").orEmpty())
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFFFFFFF)
@Composable
private fun Preview() {
    EXChatTheme {
        Main()
    }
}