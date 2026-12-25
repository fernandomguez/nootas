package com.fernandomguez.nootas.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.fernandomguez.nootas.ui.theme.GlassPanel
import com.fernandomguez.nootas.ui.theme.LargeTitle
import com.fernandomguez.nootas.ui.theme.LocalFloatingBarInset
import com.fernandomguez.nootas.ui.theme.contourGlow

@Composable
fun SettingsScreen(
    hasApiKey: Boolean,
    maskedApiKey: String?,
    onSave: (String) -> Unit,
    onClear: () -> Unit,
) {
    // Con una key guardada, el formulario solo aparece al pulsar «Añadir nueva API key».
    var editing by rememberSaveable { mutableStateOf(false) }
    // Al guardarse una key nueva (o borrarse la actual) se vuelve a la vista de resumen.
    LaunchedEffect(hasApiKey, maskedApiKey) { editing = false }
    val showForm = !hasApiKey || editing

    Column(modifier = Modifier.fillMaxSize()) {
        LargeTitle(title = "Ajustes")

        // El contenido se centra en el alto libre entre el título y la barra flotante.
        // Si no cabe (formulario abierto, teclado, horizontal), el bloque hace scroll.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(bottom = LocalFloatingBarInset.current),
            contentAlignment = Alignment.Center,
        ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AnimatedContent(
                targetState = showForm,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "apiKeyMode",
            ) { form ->
                if (form) {
                    ApiKeyForm(
                        isReplacing = hasApiKey,
                        onSave = onSave,
                        onCancel = { editing = false },
                    )
                } else {
                    SavedKeyCard(
                        maskedApiKey = maskedApiKey,
                        onAddNew = { editing = true },
                        onClear = onClear,
                    )
                }
            }

            if (showForm) {
                ApiKeyHelpCard()
            }

            GlassPanel(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "La key se guarda cifrada en este dispositivo y solo se envía a la API de Google. " +
                            "El audio se borra del servidor en cuanto se genera la nota.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        }
    }
}

/** Resumen llamativo cuando ya hay una key: tarjeta tintada con el acento y check grande. */
@Composable
private fun SavedKeyCard(maskedApiKey: String?, onAddNew: () -> Unit, onClear: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Borrar API key") },
            text = { Text("Las notas nuevas quedarán pendientes hasta que guardes otra clave.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClear()
                }) { Text("Borrar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancelar") } },
        )
    }
    GlassPanel(
        modifier = Modifier
            .fillMaxWidth()
            .contourGlow(MaterialTheme.shapes.large, width = 1.5.dp, glow = primary.copy(alpha = 0.9f)),
        fill = primary.copy(alpha = 0.16f),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(
                Modifier
                    .size(56.dp)
                    .background(primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(32.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Text("API key guardada", style = MaterialTheme.typography.titleLarge)
                Text(
                    maskedApiKey ?: "••••",
                    style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                    color = primary,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Todo listo: esta clave se usará cuando pidas crear una nota.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(onClick = onAddNew) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Añadir nueva API key")
            }
            TextButton(onClick = { confirmClear = true }) {
                Text("Borrar", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun ApiKeyForm(isReplacing: Boolean, onSave: (String) -> Unit, onCancel: () -> Unit) {
    // El campo empieza vacío: la key guardada nunca se vuelve a mostrar completa.
    var input by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    GlassPanel(Modifier.fillMaxWidth()) {
        Text(
            if (isReplacing) "Nueva API key" else "API key de Google AI Studio",
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            if (isReplacing) "Sustituirá a la que tienes guardada." else "Todavía no hay ninguna guardada.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            label = { Text("API key") },
            singleLine = true,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            trailingIcon = {
                IconButton(onClick = { visible = !visible }) {
                    Icon(
                        if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (visible) "Ocultar" else "Mostrar",
                    )
                }
            },
            shape = MaterialTheme.shapes.medium,
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = Color.Transparent,
                focusedContainerColor = Color.Transparent,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    onSave(input)
                    input = ""
                    visible = false
                },
                enabled = input.isNotBlank(),
            ) { Text("Guardar") }
            if (isReplacing) {
                TextButton(onClick = onCancel) { Text("Cancelar") }
            }
        }
    }
}
