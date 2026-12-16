package ru.nsu.podkhod

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import ru.nsu.podkhod.ui.DiaryNavigation
import ru.nsu.podkhod.ui.PodkhodTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = (application as PodkhodApplication).repository
        setContent {
            PodkhodTheme {
                DiaryNavigation(repository)
            }
        }
    }
}
