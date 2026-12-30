package com.myselfmanager.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.modules.AppModule
import com.myselfmanager.app.platform.PlatformBackHandler
import com.myselfmanager.app.ui.theme.CardEdge
import com.myselfmanager.app.ui.theme.SurfaceHigh
import com.myselfmanager.app.ui.theme.TextPrimary
import org.jetbrains.compose.resources.painterResource
import com.myselfmanager.app.ui.theme.Surface as CardColor

/**
 * Home's "+": what to keep, and a button for each module that takes it ([takers]), side by side
 * just above the keyboard. A tap on one keeps it ([onKeep]); there is nothing else to confirm. It is
 * drawn in the screen itself, not a window of its own, like Tasks' "New task".
 */
@Composable
internal fun AddSheet(takers: List<AppModule>, onKeep: (AppModule, String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val ready = text.isNotBlank()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    PlatformBackHandler(enabled = true, onBack = onDismiss)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "Close",
                    onClick = onDismiss,
                ),
        )
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = SurfaceHigh,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().testTag("add-sheet"),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("Try “Call Rita tomorrow”") },
                    maxLines = 4,
                    shape = RoundedCornerShape(20.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("add-field"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    takers.forEach { module ->
                        Surface(
                            onClick = { onKeep(module, text.trim()) },
                            enabled = ready,
                            shape = RoundedCornerShape(20.dp),
                            color = CardColor,
                            border = CardEdge,
                            modifier = Modifier
                                .weight(1f)
                                .alpha(if (ready) 1f else 0.45f)
                                .testTag("add-to-${module.id}")
                                .semantics { contentDescription = "Add as ${module.keepsAs(text).lowercase()}" },
                        ) {
                            Column(
                                Modifier.padding(vertical = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(painterResource(module.icon), contentDescription = null, tint = module.tint, modifier = Modifier.size(26.dp))
                                Text(module.keepsAs(text), color = TextPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}
