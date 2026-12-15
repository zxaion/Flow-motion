package com.zxaion.flowmotion

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.zxaion.flowmotion.ui.FlowMotionApp
import com.zxaion.flowmotion.ui.theme.FlowMotionTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FlowMotionTheme {
                FlowMotionApp()
            }
        }
    }
}
