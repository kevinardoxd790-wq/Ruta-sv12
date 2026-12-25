package com.example.ui

enum class VehicleMarkerStyle(val id: String, val label: String) {
    ARROW("arrow", "Flecha"),
    CAR("car", "Carro"),
    MOTO("moto", "Moto"),
    MASCOT("mascot", "Mascota");

    companion object {
        fun fromId(id: String?): VehicleMarkerStyle =
            entries.firstOrNull { it.id == id } ?: ARROW
    }
}

enum class VehicleMarkerColor(val id: String, val label: String, val argb: Int) {
    BLUE("blue", "Azul SV", 0xFF0B66FF.toInt()),
    CORAL("coral", "Rojo", 0xFFE63946.toInt()),
    EMERALD("emerald", "Verde", 0xFF10B981.toInt()),
    GOLD("gold", "Dorado", 0xFFF59E0B.toInt()),
    PURPLE("purple", "Morado", 0xFF7C3AED.toInt()),
    SLATE("slate", "Grafito", 0xFF1F2937.toInt());

    companion object {
        fun fromId(id: String?): VehicleMarkerColor =
            entries.firstOrNull { it.id == id } ?: BLUE
    }
}

object SpeedAlertOptions {
    val offsetsKmh = listOf(5, 10, 15)
    const val DEFAULT_OFFSET_KMH = 10
}
