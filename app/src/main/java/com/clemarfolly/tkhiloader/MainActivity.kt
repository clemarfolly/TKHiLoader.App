package com.clemarfolly.tkhiloader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.clemarfolly.tkhiloader.ui.TkHiLoaderApp
import com.clemarfolly.tkhiloader.ui.TkTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TkTheme {
                TkHiLoaderApp()
            }
        }
    }
}
