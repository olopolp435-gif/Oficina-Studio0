package com.example.mcp

/**
 * Complete JSON-Schema registry of all 28 real MCP tools exposed by Forge3D.
 */
object McpToolCatalog {

    val allTools: List<McpToolSpec> = listOf(
        // --- Leitura & Interface ---
        McpToolSpec(
            name = "get_scene",
            category = "Cena & UI",
            description = "Retorna o estado completo da cena atual: objetos, coleções, materiais, luzes, câmeras e animação.",
            requiredPermission = McpPermission.READ_SCENE,
            inputSchemaJson = """{"type":"object","properties":{}}"""
        ),
        McpToolSpec(
            name = "get_selected_object",
            category = "Cena & UI",
            description = "Retorna propriedades detalhadas do objeto selecionado (transformações, bounding box, malha, material, máscara).",
            requiredPermission = McpPermission.READ_SCENE,
            inputSchemaJson = """{"type":"object","properties":{}}"""
        ),
        McpToolSpec(
            name = "select_object",
            category = "Cena & UI",
            description = "Seleciona um objeto da cena pelo ID ou nome.",
            requiredPermission = McpPermission.READ_SCENE,
            inputSchemaJson = """{"type":"object","properties":{"id":{"type":"string"},"name":{"type":"string"},"multi":{"type":"boolean"}}}"""
        ),
        McpToolSpec(
            name = "get_app_settings",
            category = "Cena & UI",
            description = "Retorna as configurações atuais do editor (qualidade, sombreamento, grade, sombras, wireframe, snap).",
            requiredPermission = McpPermission.READ_SCENE,
            inputSchemaJson = """{"type":"object","properties":{}}"""
        ),
        McpToolSpec(
            name = "update_app_settings",
            category = "Cena & UI",
            description = "Altera configurações do aplicativo (shading_mode, matcap_preset, quality, show_grid, show_axes, show_shadows, show_wireframe, snap_enabled).",
            requiredPermission = McpPermission.SCENE_ENV,
            inputSchemaJson = """{"type":"object","properties":{"shading_mode":{"type":"string","enum":["MATERIAL","CLAY","MATCAP","SOLID"]},"matcap_preset":{"type":"string","enum":["GREY_CLAY","TERRACOTTA","IVORY","BRONZE","BLUE_CLAY"]},"quality":{"type":"string","enum":["LOW","MEDIUM","HIGH"]},"show_grid":{"type":"boolean"},"show_axes":{"type":"boolean"},"show_shadows":{"type":"boolean"},"show_wireframe":{"type":"boolean"},"snap_enabled":{"type":"boolean"}}}"""
        ),
        McpToolSpec(
            name = "open_panel",
            category = "Cena & UI",
            description = "Abre telas/ferramentas do editor (MODELING, SCULPT, MATERIALS, RENDER, ANIMATION), painéis (hierarchy/properties) e modo de edição/ferramenta.",
            requiredPermission = McpPermission.SCENE_ENV,
            inputSchemaJson = """{"type":"object","properties":{"screen":{"type":"string","enum":["MODELING","SCULPT","MATERIALS","RENDER","ANIMATION"]},"show_hierarchy":{"type":"boolean"},"show_properties":{"type":"boolean"},"edit_mode":{"type":"string","enum":["OBJECT","VERTEX","EDGE","FACE"]},"tool":{"type":"string","enum":["SELECT","MOVE","ROTATE","SCALE"]}}}"""
        ),
        McpToolSpec(
            name = "capture_viewport",
            category = "Cena & UI",
            description = "Captura uma imagem PNG real do viewport 3D OpenGL ES 2.0 atual.",
            requiredPermission = McpPermission.READ_SCENE,
            inputSchemaJson = """{"type":"object","properties":{}}""",
            notes = "Requer tela com viewport OpenGL ativo"
        ),
        McpToolSpec(
            name = "render_scene",
            category = "Cena & UI",
            description = "Configura qualidade de renderização e captura a imagem renderizada do viewport 3D.",
            requiredPermission = McpPermission.SCENE_ENV,
            inputSchemaJson = """{"type":"object","properties":{"width":{"type":"integer"},"height":{"type":"integer"},"quality":{"type":"string"}}}""",
            notes = "Requer viewport OpenGL ativo para gerar PNG"
        ),
        McpToolSpec(
            name = "get_history_and_logs",
            category = "Cena & UI",
            description = "Consulta o histórico de desfazer/refazer, última mensagem de status e resultados/erros recentes do MCP.",
            requiredPermission = McpPermission.READ_SCENE,
            inputSchemaJson = """{"type":"object","properties":{"limit":{"type":"integer"}}}"""
        ),
        McpToolSpec(
            name = "undo",
            category = "Cena & UI",
            description = "Desfaz a última ação registrada no editor.",
            requiredPermission = McpPermission.MODELING,
            inputSchemaJson = """{"type":"object","properties":{}}"""
        ),
        McpToolSpec(
            name = "redo",
            category = "Cena & UI",
            description = "Refaz a última ação desfeita no editor.",
            requiredPermission = McpPermission.MODELING,
            inputSchemaJson = """{"type":"object","properties":{}}"""
        ),

        // --- Modelagem 3D ---
        McpToolSpec(
            name = "create_object",
            category = "Modelagem 3D",
            description = "Cria primitivas reais ou cenários procedurais: CUBE, SPHERE, ICOSPHERE, CYLINDER, CONE, PLANE, TORUS, CIRCLE, PYRAMID, TREE, HOUSE, TERRAIN.",
            requiredPermission = McpPermission.MODELING,
            inputSchemaJson = """{"type":"object","required":["type"],"properties":{"type":{"type":"string","enum":["CUBE","SPHERE","ICOSPHERE","CYLINDER","CONE","PLANE","TORUS","CIRCLE","PYRAMID","TREE","HOUSE","TERRAIN"]},"name":{"type":"string"},"size":{"type":"number"},"segments":{"type":"integer"},"position":{"type":"array","items":{"type":"number"},"minItems":3,"maxItems":3},"rotation":{"type":"array","items":{"type":"number"},"minItems":3,"maxItems":3},"scale":{"type":"array","items":{"type":"number"},"minItems":3,"maxItems":3},"material_id":{"type":"string"}}}"""
        ),
        McpToolSpec(
            name = "delete_object",
            category = "Modelagem 3D",
            description = "Exclui um objeto da cena pelo ID ou nome (requer permissão destrutiva).",
            requiredPermission = McpPermission.DESTRUCTIVE,
            inputSchemaJson = """{"type":"object","properties":{"id":{"type":"string"},"name":{"type":"string"}}}"""
        ),
        McpToolSpec(
            name = "duplicate_object",
            category = "Modelagem 3D",
            description = "Duplica um objeto existente na cena.",
            requiredPermission = McpPermission.MODELING,
            inputSchemaJson = """{"type":"object","properties":{"id":{"type":"string"},"name":{"type":"string"}}}"""
        ),
        McpToolSpec(
            name = "transform_object",
            category = "Modelagem 3D",
            description = "Move, rotaciona ou escala um objeto (absoluto ou delta), alinha ao chão ou aplica transformação à malha.",
            requiredPermission = McpPermission.MODELING,
            inputSchemaJson = """{"type":"object","properties":{"id":{"type":"string"},"name":{"type":"string"},"position":{"type":"array","items":{"type":"number"}},"rotation":{"type":"array","items":{"type":"number"}},"scale":{"type":"array","items":{"type":"number"}},"relative":{"type":"boolean"},"align_to_ground":{"type":"boolean"},"apply_transform":{"type":"boolean"},"center_pivot":{"type":"boolean"}}}"""
        ),
        McpToolSpec(
            name = "organize_hierarchy",
            category = "Cena & UI",
            description = "Organiza a hierarquia: cria coleções, move objetos, renomeia, altera visibilidade ou bloqueio.",
            requiredPermission = McpPermission.SCENE_ENV,
            inputSchemaJson = """{"type":"object","required":["action"],"properties":{"action":{"type":"string","enum":["create_collection","move_to_collection","rename","set_visibility","set_lock"]},"id":{"type":"string"},"name":{"type":"string"},"collection_id":{"type":"string"},"collection_name":{"type":"string"},"value":{"type":"boolean"}}}"""
        ),
        McpToolSpec(
            name = "edit_mesh",
            category = "Modelagem 3D",
            description = "Executa operações reais de modelagem poligonal e seleção de vértices/arestas/faces.",
            requiredPermission = McpPermission.MODELING,
            inputSchemaJson = """{"type":"object","required":["operation"],"properties":{"operation":{"type":"string","enum":["EXTRUDE","INSET","BEVEL","LOOP_CUT","SUBDIVIDE","MERGE","DISSOLVE","DELETE","DUPLICATE","SEPARATE","BRIDGE","FILL","RECALC_NORMALS","MIRROR","SMOOTH","SELECT_FACES","SELECT_VERTICES"]},"id":{"type":"string"},"amount":{"type":"number"},"indices":{"type":"array","items":{"type":"integer"}}}}"""
        ),

        // --- Escultura Digital ---
        McpToolSpec(
            name = "sculpt_object",
            category = "Escultura",
            description = "Aplica pincéis reais (DRAW, SMOOTH, GRAB, INFLATE, CLAY, CLAY_STRIPS, CREASE, FLATTEN, PINCH, SCRAPE, MASK) ou SUBDIVISION_SURFACE / VOXEL_REMESH / CLEAR_MASK.",
            requiredPermission = McpPermission.SCULPT,
            inputSchemaJson = """{"type":"object","required":["operation"],"properties":{"operation":{"type":"string","enum":["DRAW","SMOOTH","GRAB","INFLATE","CLAY","CLAY_STRIPS","CREASE","FLATTEN","PINCH","SCRAPE","MASK","SUBDIVISION_SURFACE","VOXEL_REMESH","CLEAR_MASK"]},"id":{"type":"string"},"point":{"type":"array","items":{"type":"number"}},"normal":{"type":"array","items":{"type":"number"}},"delta":{"type":"array","items":{"type":"number"}},"radius":{"type":"number"},"strength":{"type":"number"},"smoothness":{"type":"number"},"pressure":{"type":"number"},"symmetry_x":{"type":"boolean"},"invert":{"type":"boolean"},"dyntopo":{"type":"boolean"},"voxel_size":{"type":"number"},"levels":{"type":"integer"}}}"""
        ),

        // --- Materiais & Ambiente ---
        McpToolSpec(
            name = "apply_material",
            category = "Materiais & Ambiente",
            description = "Aplica material existente ou cria/atualiza cor, rugosidade, metallic, opacidade, emissivo e textura procedural.",
            requiredPermission = McpPermission.MATERIALS,
            inputSchemaJson = """{"type":"object","properties":{"object_id":{"type":"string"},"material_id":{"type":"string"},"name":{"type":"string"},"color_hex":{"type":"string"},"roughness":{"type":"number"},"metallic":{"type":"number"},"opacity":{"type":"number"},"emissive":{"type":"number"},"texture_type":{"type":"string"}}}"""
        ),
        McpToolSpec(
            name = "configure_lighting",
            category = "Materiais & Ambiente",
            description = "Adiciona ou ajusta luzes da cena (DIRECTIONAL, POINT, AREA, AMBIENT), cor, intensidade e posição.",
            requiredPermission = McpPermission.SCENE_ENV,
            inputSchemaJson = """{"type":"object","properties":{"action":{"type":"string","enum":["add","update"]},"id":{"type":"string"},"type":{"type":"string","enum":["DIRECTIONAL","POINT","AREA","AMBIENT"]},"intensity":{"type":"number"},"color_hex":{"type":"string"},"position":{"type":"array","items":{"type":"number"}}}}"""
        ),
        McpToolSpec(
            name = "configure_camera",
            category = "Materiais & Ambiente",
            description = "Configura câmera da viewport (preset, yaw, pitch, distance, target, frame_selected) ou adiciona câmera de cena.",
            requiredPermission = McpPermission.SCENE_ENV,
            inputSchemaJson = """{"type":"object","properties":{"action":{"type":"string","enum":["preset","orbit","frame_selected","add_camera"]},"preset":{"type":"string"},"yaw_deg":{"type":"number"},"pitch_deg":{"type":"number"},"distance":{"type":"number"},"fov_deg":{"type":"number"},"orthographic":{"type":"boolean"}}}"""
        ),

        // --- Animação ---
        McpToolSpec(
            name = "create_animation",
            category = "Animação",
            description = "Configura FPS, intervalo de quadros, loop e reprodução da timeline (play/pause/stop/set_frame).",
            requiredPermission = McpPermission.ANIMATION,
            inputSchemaJson = """{"type":"object","properties":{"fps":{"type":"integer"},"end_frame":{"type":"integer"},"current_frame":{"type":"integer"},"action":{"type":"string","enum":["configure","play","pause","set_frame"]}}}"""
        ),
        McpToolSpec(
            name = "create_keyframe",
            category = "Animação",
            description = "Cria, duplica ou exclui keyframes reais de POSITION, ROTATION ou SCALE para o objeto ativo ou especificado.",
            requiredPermission = McpPermission.ANIMATION,
            inputSchemaJson = """{"type":"object","properties":{"action":{"type":"string","enum":["add","delete"]},"object_id":{"type":"string"},"keyframe_id":{"type":"string"},"frame":{"type":"integer"},"property":{"type":"string","enum":["POSITION","ROTATION","SCALE"]},"interpolation":{"type":"string","enum":["LINEAR","SMOOTH","STEP","EASE_IN","EASE_OUT"]}}}"""
        ),
        McpToolSpec(
            name = "export_animation",
            category = "Animação",
            description = "Exporta trilhas e keyframes reais da animação em formato JSON estruturado.",
            requiredPermission = McpPermission.ANIMATION,
            inputSchemaJson = """{"type":"object","properties":{}}"""
        ),

        // --- Arquivos & Exportação ---
        McpToolSpec(
            name = "save_project",
            category = "Arquivos",
            description = "Salva o projeto atual no banco local Room (.f3d).",
            requiredPermission = McpPermission.FILES,
            inputSchemaJson = """{"type":"object","properties":{"save_as_name":{"type":"string"}}}"""
        ),
        McpToolSpec(
            name = "load_project",
            category = "Arquivos",
            description = "Lista projetos salvos localmente (action='list') ou carrega um projeto pelo ID/nome (action='load').",
            requiredPermission = McpPermission.FILES,
            inputSchemaJson = """{"type":"object","properties":{"action":{"type":"string","enum":["list","load"]},"id":{"type":"string"},"name":{"type":"string"}}}"""
        ),
        McpToolSpec(
            name = "delete_project",
            category = "Arquivos",
            description = "Exclui um projeto salvo localmente (requer permissão destrutiva e confirmação).",
            requiredPermission = McpPermission.DESTRUCTIVE,
            inputSchemaJson = """{"type":"object","required":["id"],"properties":{"id":{"type":"string"}}}"""
        ),
        McpToolSpec(
            name = "export_model",
            category = "Arquivos",
            description = "Exporta a cena real para OBJ, STL, GLTF, GLB (com otimização opcional para Roblox Studio) ou F3D. FBX não é suportado nativamente.",
            requiredPermission = McpPermission.FILES,
            inputSchemaJson = """{"type":"object","required":["format"],"properties":{"format":{"type":"string","enum":["OBJ","STL","GLTF","GLB","F3D","FBX"]},"filename":{"type":"string"},"scale":{"type":"number"},"optimize_for_roblox":{"type":"boolean"},"include_inline":{"type":"boolean"}}}""",
            notes = "FBX requer SDK externo proprietário — use GLB/glTF ou OBJ"
        )
    )

    fun specFor(name: String): McpToolSpec? = allTools.firstOrNull { it.name == name }
}
