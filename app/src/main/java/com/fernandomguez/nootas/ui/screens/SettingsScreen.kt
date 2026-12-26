package com.fernandomguez.nootas.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import com.fernandomguez.nootas.data.local.ThemeMode
import com.fernandomguez.nootas.ui.theme.LocalGlass
import com.fernandomguez.nootas.ui.theme.glass
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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

@Composable
fun SettingsScreen(
    hasApiKey: Boolean,
    maskedApiKey: String?,
    onSave: (String) -> Unit,
    onClear: () -> Unit,
    themeMode: ThemeMode,
    onSelectTheme: (ThemeMode) -> Unit,
) {
    // Para cambiar de key se elimina la guardada y vuelve a salir el campo.
    val showForm = !hasApiKey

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
                    ApiKeyForm(onSave = onSave)
                } else {
                    SavedKeyCard(maskedApiKey = maskedApiKey, onClear = onClear)
                }
            }

            if (showForm) {
                ApiKeyHelpCard()
            }

            ThemeCard(themeMode, onSelectTheme)
        }
        }
    }
}

/** Qué se hace con la key, al pie de su tarjeta. */
@Composable
private fun PrivacyNote() {
    HorizontalDivider(Modifier.padding(vertical = 14.dp), color = MaterialTheme.colorScheme.outlineVariant)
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

@Composable
private fun ThemeCard(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val glass = LocalGlass.current
    GlassPanel(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
        Text("Tema", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().glass(CircleShape).padding(4.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            ThemeMode.entries.forEach { mode ->
                val isSelected = mode == selected
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) glass.selected else Color.Transparent)
                        .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(mode) }),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        mode.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "«Auto» sigue el tema del teléfono.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Resumen cuando ya hay una key. */
@Composable
private fun SavedKeyCard(maskedApiKey: String?, onClear: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Eliminar API key") },
            text = { Text("Las notas nuevas quedarán pendientes hasta que guardes otra clave.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClear()
                }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancelar") } },
        )
    }
    GlassPanel(Modifier.fillMaxWidth()) {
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
        Spacer(Modifier.height(4.dp))
        TextButton(
            onClick = { confirmClear = true },
            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
        ) {
            Text("Eliminar API key", color = MaterialTheme.colorScheme.error)
        }
        PrivacyNote()
    }
}

@Composable
private fun ApiKeyForm(onSave: (String) -> Unit) {
    // El campo empieza vacío: la key guardada nunca se vuelve a mostrar completa.
    var input by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    GlassPanel(Modifier.fillMaxWidth()) {
        Text("API key de Google AI Studio", style = MaterialTheme.typography.titleMedium)
        Text(
            "Todavía no hay ninguna guardada.",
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
        Button(
            onClick = {
                onSave(input)
                input = ""
                visible = false
            },
            enabled = input.isNotBlank(),
        ) { Text("Guardar") }
        PrivacyNote()
    }
}
