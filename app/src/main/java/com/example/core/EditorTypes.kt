package com.example.core

enum class GraphicsQuality(val label: String, val renderScale: Float, val maxSubdivision: Int) {
    LOW("Baixa (Economia)", 0.7f, 2),
    MEDIUM("Média (Balanceada)", 1.0f, 3),
    HIGH("Alta (Qualidade)", 1.0f, 4)
}

enum class TransformTool(val label: String) {
    SELECT("Selecionar"),
    MOVE("Mover"),
    ROTATE("Rotacionar"),
    SCALE("Escalar")
}

enum class EditMode(val label: String) {
    OBJECT("Objeto"),
    VERTEX("Vértice"),
    EDGE("Aresta"),
    FACE("Face")
}

enum class ShadingMode(val label: String) {
    MATERIAL("Material"),
    CLAY("Clay"),
    MATCAP("MatCap"),
    SOLID("Sólido")
}

enum class MatcapPreset(val label: String, val baseHex: Long, val highlightHex: Long, val shadowHex: Long) {
    GREY_CLAY("Argila Cinza", 0xFF9EA4ADL, 0xFFE6EAF0L, 0xFF282D36L),
    TERRACOTTA("Terracota", 0xFFB86B52L, 0xFFF2C8B6L, 0xFF361D17L),
    IVORY("Marfim", 0xFFD9D2C5L, 0xFFFFFCF5L, 0xFF4A4338L),
    BRONZE("Bronze", 0xFFA47A4FL, 0xFFF5D8A8L, 0xFF261A0FL),
    BLUE_CLAY("Azul Escultura", 0xFF6B8FB8L, 0xFFD4E7FFL, 0xFF1A2838L)
}

enum class EditorScreen {
    MODELING,
    SCULPT,
    MATERIALS,
    RENDER,
    ANIMATION
}

enum class LeftRailSection(val label: String) {
    MODELING("Modelagem"),
    SCULPT("Escultura"),
    TEXTURE("Textura"),
    LIGHTING("Iluminação"),
    CAMERA("Câmera"),
    ADD("Adicionar")
}

enum class CameraViewPreset(val label: String) {
    PERSPECTIVE("Perspectiva"),
    ORTHOGRAPHIC("Ortográfica"),
    FRONT("Frontal"),
    BACK("Traseira"),
    TOP("Superior"),
    BOTTOM("Inferior"),
    RIGHT("Lateral Dir."),
    LEFT("Lateral Esq."),
    SCENE_CAMERA("Câmera da Cena")
}

enum class TransformAxis {
    NONE, X, Y, Z, ALL
}

data class EditorSettings(
    val quality: GraphicsQuality = GraphicsQuality.HIGH,
    val shadingMode: ShadingMode = ShadingMode.MATERIAL,
    val matcapPreset: MatcapPreset = MatcapPreset.GREY_CLAY,
    val showGrid: Boolean = true,
    val showShadows: Boolean = true,
    val showWireframe: Boolean = false,
    val showAxes: Boolean = true,
    val snapEnabled: Boolean = false,
    val snapStep: Float = 0.25f,
    val autoSaveEnabled: Boolean = true,
    val autoSaveIntervalSec: Int = 30,
    val proportionalEditing: Boolean = false,
    val proportionalRadius: Float = 1.2f,
    // Lower defaults make touch navigation calmer while sculpting; adjustable in Settings.
    val sculptOrbitSensitivity: Float = 0.45f,
    val sculptPanSensitivity: Float = 0.55f,
    val sculptZoomSensitivity: Float = 0.55f,
    val maxSubdivisionLimit: Int = 3
)
