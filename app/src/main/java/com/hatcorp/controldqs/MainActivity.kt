package com.hatcorp.controldqs

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.hatcorp.controldqs.setup.SetupRoute
import com.hatcorp.controldqs.ui.theme.ControlDQSTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ControlDQSTheme {
                SetupRoute()
            }
        }
    }
}
