package com.example.model

enum class VyroThemeType(
    val id: String,
    val displayName: String,
    val subtitle: String
) {
    NEBULA("NEBULA", "Nebula", "Violeta eléctrico"),
    PULSE("PULSE", "Pulse", "Azul neón"),
    INFERNO("INFERNO", "Inferno", "Rojo intenso"),
    CHROME("CHROME", "Chrome", "Plateado metálico");

    companion object {
        fun fromId(id: String?): VyroThemeType =
            entries.firstOrNull { it.id == id } ?: NEBULA
    }
}
