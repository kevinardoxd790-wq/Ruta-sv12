package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

const val MAX_USER_NICKNAME_LENGTH = 24

@Composable
fun NicknameEditorDialog(
    currentNickname: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var draft by remember(currentNickname) { mutableStateOf(currentNickname) }

    Dialog(onDismissRequest = onDismiss) {
        KeepScreenOnEffect()
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 400.dp)
                .testTag("nickname_editor_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val initials = draft.trim().take(2).uppercase().ifEmpty { "SV" }
                VibrantIconBadge(
                    startColor = androidx.compose.ui.graphics.Color(0xFF0EA5E9),
                    endColor = androidx.compose.ui.graphics.Color(0xFF2563EB),
                    size = 62.dp,
                    cornerRadius = 20.dp
                ) {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = androidx.compose.ui.graphics.Color.White
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "¿Cómo te llamamos?",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Pon tu nombre o un apodo. Se guarda solo en este teléfono, sin internet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = draft,
                    onValueChange = { updated ->
                        val singleLine = updated.replace("\n", " ").replace("\r", " ")
                        if (singleLine.length <= MAX_USER_NICKNAME_LENGTH) {
                            draft = singleLine
                        }
                    },
                    label = { Text("Tu nombre o apodo") },
                    placeholder = { Text("Ej. Kevin, Ana, Capitán…") },
                    singleLine = true,
                    supportingText = {
                        Text("${draft.length}/$MAX_USER_NICKNAME_LENGTH")
                    },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { onSave(draft) }
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("nickname_input_field")
                )

                if (currentNickname.isNotBlank()) {
                    TextButton(
                        onClick = { onSave("") },
                        modifier = Modifier
                            .align(Alignment.Start)
                            .minimumInteractiveComponentSize()
                            .testTag("nickname_clear_button")
                    ) {
                        Text("Quitar apodo")
                    }
                } else {
                    Spacer(Modifier.height(8.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("nickname_cancel_button")
                    ) {
                        Text("Cancelar")
                    }
                    Button(
                        onClick = { onSave(draft) },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("nickname_save_button")
                    ) {
                        Text(
                            text = "Guardar",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
