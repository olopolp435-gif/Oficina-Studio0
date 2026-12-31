package com.example.core

enum class GraphicsQuality(val label: String, val renderScale: Float, val maxSubdivision: Int) {
    LOW("Baixa (Economia)", 0.7f, 2),
    MEDIUM("Média (Balanceada)", 1.0f, 3),
    HIGH("Alta (Qualidade)", 1.0f, 4)
}

enum class TransformTool(val label: String) {
    SELECT("Selecionar"),
    CURSOR("Cursor 3D"),
    MOVE("Mover"),
    ROTATE("Rotacionar"),
    SCALE("Escalar"),
    TRANSFORM("Transformar"),
    ANNOTATE("Anotar"),
    MEASURE("Medir")
}

enum class EditMode(val label: String) {
    OBJECT("Modo de Objeto"),
    VERTEX("Vértice"),
    EDGE("Aresta"),
    FACE("Face")
}

enum class TransformOrientation(val label: String) {
    GLOBAL("Global"),
    LOCAL("Local"),
    NORMAL("Normal")
}

enum class TransformPivot(val label: String) {
    MEDIAN("Ponto Mediano"),
    CURSOR_3D("Cursor 3D"),
    INDIVIDUAL("Origens Individuais")
}

enum class ShadingMode(val label: String) {
    WIREFRAME("Aramado"),
    SOLID("Sólido"),
    MATERIAL("Material"),
    CLAY("Clay"),
    MATCAP("MatCap")
}

enum class MatcapPreset(val label: String, val baseHex: Long, val highlightHex: Long, val shadowHex: Long) {
    GREY_CLAY("Argila Cinza", 0xFF9EA4ADL, 0xFFE6EAF0L, 0xFF282D36L),
    TERRACOTTA("Terracota", 0xFFB86B52L, 0xFFF2C8B6L, 0xFF361D17L),
    IVORY("Marfim", 0xFFD9D2C5L, 0xFFFFFCF5L, 0xFF4A4338L),
    BRONZE("Bronze", 0xFFA47A4FL, 0xFFF5D8A8L, 0xFF261A0FL),
    BLUE_CLAY("Azul Escultura", 0xFF6B8FB8L, 0xFFD4E7FFL, 0xFF1A2838L)
}

enum class EditorScreen(val tabLabel: String) {
    LAYOUT("Layout"),
    MODELING("Modelagem"),
    SCULPT("Escultura"),
    UV_EDITING("UV Editing"),
    MATERIALS("Texturização"),
    SHADING("Sombreamento"),
    ANIMATION("Animação"),
    RENDER("Renderização"),
    COMPOSITING("Composição")
}

enum class PropertiesCategory(val label: String) {
    OBJECT("Objeto"),
    TRANSFORM("Transformar"),
    MODIFIERS("Modificadores"),
    MATERIALS("Materiais"),
    OBJECT_DATA("Dados"),
    CONSTRAINTS("Restrições"),
    RENDER("Render")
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

enum class NavigationGestureMode(val label: String) {
    ONE_FINGER_TOOL_TWO_CAMERA("1 dedo: Ferramenta / 2: Câmera"),
    ONE_FINGER_ORBIT("1 dedo: Orbitar / 2: Pan e Zoom")
}

data class GizmoDisplayOptions(
    val showNavigate: Boolean = true,
    val showActiveTools: Boolean = true,
    val showActiveObject: Boolean = true,
    val showMove: Boolean = false,
    val showRotate: Boolean = false,
    val showScale: Boolean = false
)

data class EditorSettings(
    val quality: GraphicsQuality = GraphicsQuality.HIGH,
    val shadingMode: ShadingMode = ShadingMode.MATERIAL,
    val matcapPreset: MatcapPreset = MatcapPreset.GREY_CLAY,
    val showGrid: Boolean = true,
    val showShadows: Boolean = true,
    val showWireframe: Boolean = false,
    val xRayMode: Boolean = false,
    val showAxes: Boolean = true,
    val showOverlays: Boolean = true,
    val showCursor3D: Boolean = true,
    val showGizmo: Boolean = true,
    val gizmoOptions: GizmoDisplayOptions = GizmoDisplayOptions(),
    val snapEnabled: Boolean = false,
    val snapStep: Float = 0.25f,
    val autoSaveEnabled: Boolean = true,
    val autoSaveIntervalSec: Int = 30,
    val proportionalEditing: Boolean = false,
    val proportionalRadius: Float = 1.2f,
    val maxSubdivisionLimit: Int = 3,
    val transformOrientation: TransformOrientation = TransformOrientation.GLOBAL,
    val transformPivot: TransformPivot = TransformPivot.MEDIAN,
    val navigationMode: NavigationGestureMode = NavigationGestureMode.ONE_FINGER_TOOL_TWO_CAMERA
)
