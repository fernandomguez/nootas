package com.fernandomguez.nootas.data.remote

/**
 * Raíz de composición del procesador de IA: el único sitio que conoce la implementación concreta.
 * El ViewModel y la tarea de procesado solo ven la interfaz [AudioProcessor] (Strategy).
 */
object ProcessorProvider {
    val processor: AudioProcessor by lazy { GeminiAudioProcessor() }
}
