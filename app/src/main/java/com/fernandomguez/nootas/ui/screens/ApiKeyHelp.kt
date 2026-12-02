package com.fernandomguez.nootas.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.fernandomguez.nootas.ui.theme.GlassPanel

/** Página de Google AI Studio donde se crean las API keys. */
internal const val API_KEY_URL = "https://aistudio.google.com/apikey"

private val mono = SpanStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)

internal val apiKeySteps: List<AnnotatedString> = listOf(
    buildAnnotatedString {
        append("Abre Google AI Studio (")
        withStyle(mono) { append("aistudio.google.com/apikey") }
        append(") e inicia sesión con tu cuenta de Google.")
    },
    AnnotatedString("Pulsa «Create API key» (Crear clave de API) y elige o crea un proyecto."),
    AnnotatedString("Copia la clave que aparece en pantalla."),
    AnnotatedString("Pégala en el campo de la API key, en Ajustes, y pulsa Guardar."),
)

/** Los pasos numerados y la nota de privacidad. */
@Composable
internal fun ApiKeySteps(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        apiKeySteps.forEachIndexed { index, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier
                        .size(26.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${index + 1}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(step, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 3.dp))
            }
        }
        Text(
            "Con la clave gratuita Google puede usar el contenido para mejorar sus productos. " +
                "Para reuniones confidenciales, usa una clave de un proyecto con facturación activada.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun OpenAiStudioButton() {
    val uriHandler = LocalUriHandler.current
    Button(onClick = { runCatching { uriHandler.openUri(API_KEY_URL) } }) {
        Text("Abrir Google AI Studio")
        Spacer(Modifier.width(8.dp))
        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun KeyBadge() {
    Box(
        Modifier
            .size(40.dp)
            .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Key, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
    }
}

/** Aviso compacto de la pantalla Grabar: se despliega para mostrar los pasos. */
@Composable
fun ApiKeyBanner(onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    GlassPanel(modifier, contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KeyBadge()
            Column(Modifier.weight(1f)) {
                Text("Falta la API key", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Puedes grabar igualmente: la nota quedará pendiente.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ApiKeySteps()
                OpenAiStudioButton()
            }
        }
        FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "Ocultar pasos" else "Cómo conseguirla")
            }
            TextButton(onClick = onOpenSettings) { Text("Ir a Ajustes") }
        }
    }
}

/** Instrucciones completas, para la pantalla de Ajustes. */
@Composable
fun ApiKeyHelpCard(modifier: Modifier = Modifier) {
    GlassPanel(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KeyBadge()
            Text("Cómo conseguir tu API key", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.size(16.dp))
        ApiKeySteps()
        Spacer(Modifier.size(16.dp))
        OpenAiStudioButton()
    }
}

/** Colores de botón tonales sobre vidrio, reutilizables. */
@Composable
internal fun glassTonalButtonColors() = ButtonDefaults.filledTonalButtonColors(
    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
    contentColor = MaterialTheme.colorScheme.primary,
)
