package com.example.util

import java.util.Locale

object LocationShareFormatter {

    fun googleMapsUrl(latitude: Double, longitude: Double): String {
        val latStr = String.format(Locale.US, "%.6f", latitude)
        val lonStr = String.format(Locale.US, "%.6f", longitude)
        return "https://maps.google.com/?q=$latStr,$lonStr"
    }

    fun wazeUrl(latitude: Double, longitude: Double): String {
        val latStr = String.format(Locale.US, "%.6f", latitude)
        val lonStr = String.format(Locale.US, "%.6f", longitude)
        return "https://waze.com/ul?ll=$latStr,$lonStr&navigate=yes"
    }

    fun buildShareMessage(label: String, latitude: Double, longitude: Double): String {
        val latStr = String.format(Locale.US, "%.6f", latitude)
        val lonStr = String.format(Locale.US, "%.6f", longitude)
        val cleanLabel = label.trim().ifBlank { "Mi ubicación de llegada" }
        val gmaps = googleMapsUrl(latitude, longitude)
        val waze = wazeUrl(latitude, longitude)
        return buildString {
            appendLine("Llegué a: $cleanLabel")
            appendLine("Coordenadas: $latStr, $lonStr")
            appendLine()
            appendLine("Abrir en Google Maps:")
            appendLine(gmaps)
            appendLine()
            appendLine("Abrir en Waze:")
            append(waze)
        }
    }
}
