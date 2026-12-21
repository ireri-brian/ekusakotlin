package org.ekusa.ekusapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dagger.hilt.android.AndroidEntryPoint
import org.ekusa.ekusapp.navigation.EkusApp
import org.ekusa.ekusapp.core.design.EkusTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { EkusTheme { EkusApp() } }
    }
}
