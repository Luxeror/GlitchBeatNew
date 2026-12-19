package com.glitchbeat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider

class MainActivity : ComponentActivity() {
    private lateinit var vm: Vm

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vm = ViewModelProvider(this)[Vm::class.java]
        setContent {
            BloodTheme {
                Surface(Modifier.fillMaxSize(), color = Ink) { App(vm) }
            }
        }
    }

    /** Свернули приложение — ставим предпросмотр на паузу, чтобы музыка не играла в фоне. */
    override fun onStop() { super.onStop(); vm.preview.pause() }
}
