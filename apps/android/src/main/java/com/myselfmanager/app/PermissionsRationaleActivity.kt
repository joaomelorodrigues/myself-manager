package com.myselfmanager.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.ui.theme.HealthSyncTheme

/**
 * Shown by Health Connect from the privacy / permissions rationale intent, and
 * from the Android 14+ permission usage screen.
 */
class PermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HealthSyncTheme {
                RationaleScreen()
            }
        }
    }
}

@Composable
private fun RationaleScreen() {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        Text("Why Myself Manager reads health data", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        Text(
            "It is a personal copy. It reads what Samsung Health has already put in Health Connect " +
                "and sends each Lisbon day to your own Myself Manager Server.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Each day includes steps, distance, calories, workouts without GPS routes, heart rate, " +
                "heart rate variability, sleep, weight, body fat, lean mass, height, oxygen, blood pressure, breathing, " +
                "nutrition and hydration. Each record keeps its time, unit and source app.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Background read lets the sync run with the app closed. " +
                "History lets it recover days older than 30 days. Without it, Health Connect hides that data. " +
                "Nothing leaves the phone except to the Myself Manager Server you sign in to. The sign-in stays in the Android keystore.",
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
