package com.myself.app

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
import com.myself.app.ui.theme.HealthSyncTheme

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
        Text("Porque é que o Myself lê dados de saúde", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        Text(
            "É uma cópia pessoal, só neste telemóvel. Lê o que o Samsung Health já pôs no Health Connect " +
                "e grava um ficheiro JSON por dia de Lisboa numa pasta do NAS Synology.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "O ficheiro inclui passos, distância, calorias, treinos sem rota GPS, frequência cardíaca, " +
                "variabilidade, sono, peso, gordura, massa magra, altura, oxigénio, tensão, respiração, " +
                "nutrição e hidratação. Cada registo guarda a hora, a unidade e a aplicação de origem.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "A leitura em segundo plano deixa a sincronização correr com a aplicação fechada. " +
                "O histórico deixa recuperar dias anteriores a 30 dias. Sem isso, o Health Connect esconde esses dados. " +
                "Nada sai do telemóvel além do NAS que configurares. A palavra-passe fica no cofre do Android.",
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
