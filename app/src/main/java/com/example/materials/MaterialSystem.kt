package com.example.materials

import android.graphics.Bitmap
import android.graphics.Color
import com.example.core.Vec2
import kotlin.math.sin
import kotlin.math.sqrt

enum class ProceduralTextureType(val label: String) {
    NONE("Nenhuma (Cor Sólida)"),
    CHECKER("Xadrez UV"),
    GRID("Grade Técnica"),
    WOOD("Madeira"),
    BRICK("Tijolo"),
    NOISE("Concreto / Ruído"),
    CUSTOM("Imagem Personalizada")
}

data class MaterialData(
    val id: String,
    val name: String,
    val colorArgb: Long = 0xFF9EAAB8L,
    val roughness: Float = 0.55f,
    val metallic: Float = 0.08f,
    val opacity: Float = 1.0f,
    val emissiveStrength: Float = 0f,
    val textureType: ProceduralTextureType = ProceduralTextureType.NONE,
    val customTextureUri: String? = null,
    val uvScale: Vec2 = Vec2(1f, 1f),
    val uvOffset: Vec2 = Vec2(0f, 0f)
) {
    val red: Float get() = ((colorArgb shr 16) and 0xFF) / 255f
    val green: Float get() = ((colorArgb shr 8) and 0xFF) / 255f
    val blue: Float get() = (colorArgb and 0xFF) / 255f
}

object MaterialLibrary {
    val DEFAULT_ID = "mat_default"

    val presets: List<MaterialData> = listOf(
        MaterialData(
            id = DEFAULT_ID,
            name = "Material padrão",
            colorArgb = 0xFF9BA7B8L,
            roughness = 0.48f,
            metallic = 0.12f
        ),
        MaterialData(
            id = "mat_clay",
            name = "Argila Escultura",
            colorArgb = 0xFFC78F72L,
            roughness = 0.85f,
            metallic = 0.0f
        ),
        MaterialData(
            id = "mat_chrome",
            name = "Metal Polido",
            colorArgb = 0xFFD2DCE8L,
            roughness = 0.12f,
            metallic = 0.95f
        ),
        MaterialData(
            id = "mat_gold",
            name = "Ouro Escovado",
            colorArgb = 0xFFE6B64CL,
            roughness = 0.25f,
            metallic = 0.9f
        ),
        MaterialData(
            id = "mat_blue_plastic",
            name = "Plástico Azul",
            colorArgb = 0xFF2B7FFFL,
            roughness = 0.35f,
            metallic = 0.05f
        ),
        MaterialData(
            id = "mat_glass",
            name = "Vidro Translúcido",
            colorArgb = 0xFF8CC8FFL,
            roughness = 0.08f,
            metallic = 0.05f,
            opacity = 0.42f
        ),
        MaterialData(
            id = "mat_wood",
            name = "Madeira Natural",
            colorArgb = 0xFFA47148L,
            roughness = 0.72f,
            metallic = 0.0f,
            textureType = ProceduralTextureType.WOOD
        ),
        MaterialData(
            id = "mat_concrete",
            name = "Concreto",
            colorArgb = 0xFF8C929AL,
            roughness = 0.92f,
            metallic = 0.0f,
            textureType = ProceduralTextureType.NOISE
        ),
        MaterialData(
            id = "mat_checker",
            name = "Teste UV Xadrez",
            colorArgb = 0xFFFFFFFFL,
            roughness = 0.5f,
            metallic = 0.0f,
            textureType = ProceduralTextureType.CHECKER,
            uvScale = Vec2(2f, 2f)
        ),
        MaterialData(
            id = "mat_emissive",
            name = "Neon Ciano",
            colorArgb = 0xFF22D3EEL,
            roughness = 0.2f,
            metallic = 0.0f,
            emissiveStrength = 0.85f
        )
    )
}

/**
 * Generates crisp procedural Bitmap textures for UV preview, wood, concrete, brick, and grid maps.
 */
object TextureGenerator {
    fun generate(type: ProceduralTextureType, size: Int = 256): Bitmap? {
        if (type == ProceduralTextureType.NONE || type == ProceduralTextureType.CUSTOM) return null
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val v = y.toFloat() / size
                val c = when (type) {
                    ProceduralTextureType.CHECKER -> {
                        val cx = (u * 8).toInt() % 2
                        val cy = (v * 8).toInt() % 2
                        if ((cx + cy) % 2 == 0) Color.rgb(225, 232, 240) else Color.rgb(71, 85, 105)
                    }
                    ProceduralTextureType.GRID -> {
                        val gx = x % 32
                        val gy = y % 32
                        if (gx < 2 || gy < 2) Color.rgb(59, 130, 246) else Color.rgb(30, 41, 59)
                    }
                    ProceduralTextureType.WOOD -> {
                        val ring = sin((u * 14f + sin(v * 6f) * 0.45f) * 3.14159f) * 0.5f + 0.5f
                        val r = (135 + ring * 55).toInt().coerceIn(0, 255)
                        val g = (88 + ring * 45).toInt().coerceIn(0, 255)
                        val b = (52 + ring * 25).toInt().coerceIn(0, 255)
                        Color.rgb(r, g, b)
                    }
                    ProceduralTextureType.BRICK -> {
                        val row = (v * 8).toInt()
                        val offset = if (row % 2 == 0) 0f else 0.5f
                        val fx = ((u * 4f + offset) % 1f)
                        val fy = (v * 8f) % 1f
                        if (fx < 0.06f || fy < 0.1f) Color.rgb(185, 190, 198)
                        else Color.rgb(168, 76, 62)
                    }
                    ProceduralTextureType.NOISE -> {
                        val hash = ((x * 374761393 + y * 668265263) xor (x * 1274126177)) and 0xFF
                        val grain = 160 + (hash % 65) - 32
                        val subtle = (sqrt((u - 0.5f) * (u - 0.5f) + (v - 0.5f) * (v - 0.5f)) * 20).toInt()
                        val vCol = (grain - subtle).coerceIn(100, 230)
                        Color.rgb(vCol, vCol, vCol)
                    }
                    else -> Color.WHITE
                }
                pixels[y * size + x] = c
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return bmp
    }
}
