package com.rucksgames.flowers.core.anim

/**
 * Predefinições de filtro descritas por parâmetros simples (a matriz de cor é montada no módulo effects).
 * Valores: saturação/contraste/brilho em -1..1, temperatura/matiz -1..1, fade 0..1, vinheta 0..1, granulado 0..1.
 */
data class FilterPreset(
    val id: String,
    val name: String,
    val category: String,
    val saturation: Float = 0f,
    val contrast: Float = 0f,
    val brightness: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val fade: Float = 0f,
    val vignette: Float = 0f,
    val grain: Float = 0f,
    val mono: Boolean = false,
    val sepia: Boolean = false,
    /** Cor das sombras (tinge pretos), RGB 0..1, e intensidade. */
    val shadowTint: Triple<Float, Float, Float>? = null,
)

object FilterPresets {
    val all: List<FilterPreset> = listOf(
        // Retrato
        FilterPreset("pt_porcelain", "Porcelana", "Retrato", saturation = -0.1f, brightness = 0.06f, warmth = 0.08f, contrast = -0.05f),
        FilterPreset("pt_peach", "Pêssego", "Retrato", warmth = 0.25f, tint = 0.08f, brightness = 0.04f, saturation = 0.05f),
        FilterPreset("pt_glow", "Pele Luz", "Retrato", brightness = 0.08f, contrast = -0.1f, fade = 0.08f, warmth = 0.1f),
        FilterPreset("pt_rose", "Rosé", "Retrato", tint = 0.2f, warmth = 0.1f, saturation = -0.05f),
        FilterPreset("pt_natural", "Natural", "Retrato", contrast = 0.06f, saturation = 0.08f),
        // Cinema
        FilterPreset("cn_teal", "Laranja e Azul", "Cinema", contrast = 0.18f, saturation = 0.1f, warmth = 0.12f, shadowTint = Triple(0.0f, 0.35f, 0.45f), vignette = 0.25f),
        FilterPreset("cn_noir", "Noir", "Cinema", mono = true, contrast = 0.35f, vignette = 0.45f, grain = 0.25f),
        FilterPreset("cn_blockbuster", "Blockbuster", "Cinema", contrast = 0.25f, saturation = -0.1f, warmth = -0.08f, vignette = 0.3f),
        FilterPreset("cn_crimson", "Carmim", "Cinema", contrast = 0.2f, saturation = -0.2f, shadowTint = Triple(0.45f, 0.02f, 0.06f), vignette = 0.35f),
        FilterPreset("cn_bleach", "Lavado", "Cinema", saturation = -0.45f, contrast = 0.3f),
        FilterPreset("cn_matrix", "Código", "Cinema", tint = -0.3f, contrast = 0.2f, saturation = -0.2f, shadowTint = Triple(0.0f, 0.25f, 0.05f)),
        // Vintage
        FilterPreset("vt_polaroid", "Polaroide", "Vintage", fade = 0.2f, warmth = 0.15f, saturation = -0.15f, vignette = 0.2f),
        FilterPreset("vt_70s", "Anos 70", "Vintage", warmth = 0.3f, saturation = -0.1f, fade = 0.15f, grain = 0.3f),
        FilterPreset("vt_kodak", "Filme Dourado", "Vintage", warmth = 0.22f, contrast = 0.1f, saturation = 0.1f, grain = 0.2f),
        FilterPreset("vt_sepia", "Sépia", "Vintage", sepia = true, vignette = 0.3f, grain = 0.15f),
        FilterPreset("vt_faded", "Desbotado", "Vintage", fade = 0.35f, saturation = -0.25f, contrast = -0.1f),
        FilterPreset("vt_vhs", "Videocassete", "Vintage", saturation = 0.15f, fade = 0.1f, tint = 0.1f, grain = 0.35f),
        // P&B
        FilterPreset("bw_classic", "Clássico P&B", "P&B", mono = true, contrast = 0.1f),
        FilterPreset("bw_high", "Alto Contraste", "P&B", mono = true, contrast = 0.45f),
        FilterPreset("bw_soft", "P&B Suave", "P&B", mono = true, contrast = -0.15f, fade = 0.15f),
        FilterPreset("bw_grain", "Granulado", "P&B", mono = true, contrast = 0.2f, grain = 0.5f, vignette = 0.3f),
        // Comida
        FilterPreset("fd_fresh", "Fresco", "Comida", saturation = 0.25f, brightness = 0.05f, contrast = 0.08f),
        FilterPreset("fd_warm", "Forno", "Comida", warmth = 0.3f, saturation = 0.15f),
        FilterPreset("fd_sweet", "Doce", "Comida", tint = 0.12f, brightness = 0.06f, saturation = 0.1f),
        // Paisagem
        FilterPreset("ls_vivid", "Vívido", "Paisagem", saturation = 0.35f, contrast = 0.12f),
        FilterPreset("ls_forest", "Floresta", "Paisagem", tint = -0.12f, saturation = 0.15f, contrast = 0.1f),
        FilterPreset("ls_ocean", "Oceano", "Paisagem", warmth = -0.25f, saturation = 0.15f),
        FilterPreset("ls_golden", "Hora Dourada", "Paisagem", warmth = 0.35f, brightness = 0.05f, saturation = 0.1f),
        FilterPreset("ls_misty", "Neblina", "Paisagem", fade = 0.3f, contrast = -0.2f, saturation = -0.15f, brightness = 0.05f),
        // Noite
        FilterPreset("nt_city", "Cidade Noturna", "Noite", warmth = -0.2f, contrast = 0.2f, saturation = 0.15f, vignette = 0.3f),
        FilterPreset("nt_neon", "Neon", "Noite", saturation = 0.45f, contrast = 0.2f, tint = 0.15f),
        FilterPreset("nt_moon", "Luar", "Noite", warmth = -0.35f, saturation = -0.2f, brightness = -0.05f),
        // Verão
        FilterPreset("sm_sun", "Sol", "Verão", warmth = 0.25f, brightness = 0.08f, saturation = 0.2f),
        FilterPreset("sm_beach", "Praia", "Verão", warmth = 0.1f, saturation = 0.25f, brightness = 0.06f, contrast = 0.05f),
        FilterPreset("sm_tropic", "Tropical", "Verão", saturation = 0.4f, tint = -0.06f, warmth = 0.1f),
        // Estético
        FilterPreset("ae_dark", "Sombrio", "Estético", brightness = -0.08f, contrast = 0.25f, saturation = -0.3f, vignette = 0.45f),
        FilterPreset("ae_flowers", "Flowers", "Estético", contrast = 0.2f, saturation = -0.1f, shadowTint = Triple(0.35f, 0.0f, 0.05f), vignette = 0.4f, grain = 0.1f),
        FilterPreset("ae_pastel", "Pastel", "Estético", fade = 0.25f, saturation = -0.2f, brightness = 0.08f, tint = 0.06f),
        FilterPreset("ae_cold", "Gélido", "Estético", warmth = -0.4f, saturation = -0.15f, contrast = 0.1f),
        FilterPreset("ae_dream", "Sonhador", "Estético", fade = 0.2f, brightness = 0.06f, tint = 0.12f, contrast = -0.1f),
        FilterPreset("ae_moody", "Melancolia", "Estético", saturation = -0.35f, contrast = 0.15f, warmth = -0.1f, fade = 0.1f),
    )

    val categories: List<String> = all.map { it.category }.distinct()

    private val byId = all.associateBy { it.id }

    fun get(id: String?): FilterPreset? = id?.let { byId[it] }
}
