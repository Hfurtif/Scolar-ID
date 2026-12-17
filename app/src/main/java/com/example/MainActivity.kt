package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import com.example.di.AppContainer
import com.example.ui.navigation.ScolarIdRoot
import com.example.ui.theme.ScolarIdTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val container = remember { AppContainer.getInstance(applicationContext) }
            ScolarIdTheme {
                ScolarIdRoot(container = container)
            }
        }
    }
}
