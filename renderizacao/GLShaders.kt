package com.example.render

import android.opengl.GLES20
import android.util.Log

object GLShaders {
    private const val TAG = "Forge3D_GL"

    // 100% strict GLSL ES 1.00 compatible with view-space normal support (Clay/MatCap) & Sculpt Mask attribute
    const val MESH_VERTEX = """
        uniform mat4 uMVP;
        uniform mat4 uModel;
        uniform mat3 uNormalMatrix;
        uniform mat3 uViewMatrix3;
        attribute vec3 aPos;
        attribute vec3 aNormal;
        attribute vec2 aUV;
        attribute float aMask;
        varying vec3 vWorldPos;
        varying vec3 vNormal;
        varying vec3 vViewNormal;
        varying vec2 vUV;
        varying float vMask;
        void main() {
            vec4 wp = uModel * vec4(aPos, 1.0);
            vWorldPos = wp.xyz;
            vec3 n = uNormalMatrix * aNormal;
            float nLen = length(n);
            vec3 wn = nLen > 0.0001 ? n / nLen : vec3(0.0, 1.0, 0.0);
            vNormal = wn;
            vec3 vn = uViewMatrix3 * wn;
            float vnLen = length(vn);
            vViewNormal = vnLen > 0.0001 ? vn / vnLen : vec3(0.0, 0.0, 1.0);
            vUV = aUV;
            vMask = aMask;
            gl_Position = uMVP * vec4(aPos, 1.0);
        }
    """

    // uShadingMode: 0 = MATERIAL, 1 = CLAY (Blender studio clay), 2 = MATCAP, 3 = SOLID
    const val MESH_FRAGMENT = """
        precision mediump float;
        uniform int uShadingMode;
        uniform vec3 uMatcapBase;
        uniform vec3 uMatcapHighlight;
        uniform vec3 uMatcapShadow;
        uniform vec3 uBaseColor;
        uniform float uRoughness;
        uniform float uMetallic;
        uniform float uOpacity;
        uniform float uEmissive;
        uniform vec3 uViewPos;
        uniform vec3 uAmbientColor;
        uniform int uLightCount;
        uniform vec3 uLightPos0;
        uniform vec3 uLightPos1;
        uniform vec3 uLightPos2;
        uniform vec3 uLightPos3;
        uniform vec3 uLightColor0;
        uniform vec3 uLightColor1;
        uniform vec3 uLightColor2;
        uniform vec3 uLightColor3;
        uniform float uLightInt0;
        uniform float uLightInt1;
        uniform float uLightInt2;
        uniform float uLightInt3;
        uniform int uLightType0;
        uniform int uLightType1;
        uniform int uLightType2;
        uniform int uLightType3;
        uniform int uHasTexture;
        uniform sampler2D uTexture;
        uniform int uSelected;
        varying vec3 vWorldPos;
        varying vec3 vNormal;
        varying vec3 vViewNormal;
        varying vec2 vUV;
        varying float vMask;

        vec3 evalLight(vec3 N, vec3 V, vec3 base, float shininess, vec3 lPos, vec3 lCol, float lInt, int lType) {
            vec3 L;
            float atten = 1.0;
            if (lType == 0) {
                L = normalize(lPos);
            } else {
                vec3 diff = lPos - vWorldPos;
                float dist = length(diff);
                L = dist > 0.001 ? diff / dist : vec3(0.0, 1.0, 0.0);
                atten = 1.0 / (1.0 + 0.04 * dist * dist);
            }
            float NdotL = max(dot(N, L), 0.0);
            vec3 H = normalize(L + V);
            float spec = pow(max(dot(N, H), 0.0), shininess);
            vec3 diffuseCol = base * (1.0 - uMetallic * 0.72);
            vec3 specCol = mix(vec3(0.35), base, uMetallic) * (1.0 - uRoughness * 0.65);
            return (diffuseCol * NdotL + specCol * spec) * lCol * lInt * atten;
        }

        void main() {
            vec3 N = normalize(vNormal);
            vec3 VN = normalize(vViewNormal);
            if (!gl_FrontFacing) {
                N = -N;
                VN = -VN;
            }
            vec3 V = normalize(uViewPos - vWorldPos);
            vec3 result;
            float outAlpha = clamp(uOpacity, 0.08, 1.0);

            if (uShadingMode == 2) {
                // True Blender-style procedural MatCap driven by view-space normal
                vec2 mUv = VN.xy * 0.5 + 0.5;
                vec3 keyDir = normalize(vec3(-0.38, 0.55, 0.74));
                vec3 fillDir = normalize(vec3(0.58, -0.35, 0.73));
                float ndlKey = max(dot(VN, keyDir), 0.0);
                float ndlFill = max(dot(VN, fillDir), 0.0);
                float spec = pow(max(dot(VN, normalize(keyDir + vec3(0.0, 0.0, 1.0))), 0.0), 36.0);
                float cavity = pow(max(mUv.y, 0.0), 0.6) * 0.14;
                float rim = pow(1.0 - max(VN.z, 0.0), 3.0);
                result = mix(uMatcapShadow, uMatcapBase, clamp(ndlKey * 0.85 + ndlFill * 0.35 + cavity, 0.0, 1.0));
                result = mix(result, uMatcapHighlight, clamp(spec * 0.65 + rim * 0.18, 0.0, 1.0));
                outAlpha = 1.0;
            } else if (uShadingMode == 1) {
                // Classic Blender Studio Clay (soft warm-grey matte clay + gentle key/fill/rim)
                vec3 clayBase = vec3(0.66, 0.67, 0.69);
                vec3 kL = normalize(vec3(0.55, 0.82, 0.58));
                vec3 fL = normalize(vec3(-0.72, 0.28, -0.45));
                vec3 rL = normalize(vec3(-0.25, 0.55, -0.80));
                float wrapKey = clamp((dot(N, kL) + 0.35) / 1.35, 0.0, 1.0);
                float fill = max(dot(N, fL), 0.0) * 0.34;
                float rim = pow(1.0 - max(dot(N, V), 0.0), 2.8) * 0.26;
                float softSpec = pow(max(dot(N, normalize(kL + V)), 0.0), 18.0) * 0.12;
                float hemi = N.y * 0.5 + 0.5;
                vec3 studio = mix(vec3(0.24, 0.25, 0.28), vec3(0.52, 0.54, 0.58), hemi);
                result = clayBase * (studio * 0.55 + vec3(1.0, 0.97, 0.92) * wrapKey * 0.82 + vec3(0.76, 0.84, 1.0) * fill)
                       + vec3(0.95, 0.97, 1.0) * (softSpec + rim + max(dot(N, rL), 0.0) * 0.08);
                outAlpha = 1.0;
            } else if (uShadingMode == 3) {
                // Clean Solid matte studio shading
                vec3 sBase = vec3(0.58, 0.60, 0.64);
                float ndl = max(dot(VN, normalize(vec3(0.35, 0.65, 0.72))), 0.0);
                result = sBase * (0.38 + ndl * 0.62);
                outAlpha = 1.0;
            } else {
                // Full Material + Texture mode
                vec3 base = uBaseColor;
                if (uHasTexture == 1) {
                    base = base * texture2D(uTexture, vUV).rgb;
                }
                float hemi = N.y * 0.5 + 0.5;
                vec3 sky = vec3(0.48, 0.56, 0.72);
                vec3 ground = vec3(0.16, 0.19, 0.25);
                result = base * (uAmbientColor * 0.52 + mix(ground, sky, hemi) * 0.52);
                float shininess = mix(128.0, 8.0, clamp(uRoughness, 0.04, 1.0));
                if (uLightCount > 0) result += evalLight(N, V, base, shininess, uLightPos0, uLightColor0, uLightInt0, uLightType0);
                if (uLightCount > 1) result += evalLight(N, V, base, shininess, uLightPos1, uLightColor1, uLightInt1, uLightType1);
                if (uLightCount > 2) result += evalLight(N, V, base, shininess, uLightPos2, uLightColor2, uLightInt2, uLightType2);
                if (uLightCount > 3) result += evalLight(N, V, base, shininess, uLightPos3, uLightColor3, uLightInt3, uLightType3);

                float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0);
                vec3 rimColor = uSelected == 1 ? vec3(0.96, 0.52, 0.08) : vec3(0.55, 0.62, 0.72);
                result += rimColor * rim * (uSelected == 1 ? 0.34 : 0.12);
                result += base * uEmissive;
            }

            // Visually darken masked regions (Blender charcoal mask feedback)
            if (vMask > 0.01) {
                result = mix(result, vec3(0.14, 0.12, 0.18), clamp(vMask, 0.0, 0.82));
            }

            gl_FragColor = vec4(clamp(result, 0.0, 1.0), outAlpha);
        }
    """

    const val LINE_VERTEX = """
        uniform mat4 uMVP;
        uniform float uPointSize;
        attribute vec3 aPos;
        varying vec3 vWorldPos;
        void main() {
            vWorldPos = aPos;
            gl_Position = uMVP * vec4(aPos, 1.0);
            gl_PointSize = uPointSize;
        }
    """

    const val LINE_FRAGMENT = """
        precision mediump float;
        uniform vec4 uColor;
        uniform float uFadeRadius;
        varying vec3 vWorldPos;
        void main() {
            float alpha = uColor.a;
            if (uFadeRadius > 0.0) {
                float d = length(vWorldPos.xz);
                alpha *= clamp(1.0 - d / uFadeRadius, 0.0, 1.0);
            }
            gl_FragColor = vec4(uColor.rgb, alpha);
        }
    """

    const val BG_VERTEX = """
        attribute vec2 aPos;
        varying float vY;
        void main() {
            vY = aPos.y * 0.5 + 0.5;
            gl_Position = vec4(aPos, 0.999, 1.0);
        }
    """

    const val BG_FRAGMENT = """
        precision mediump float;
        uniform vec3 uTopColor;
        uniform vec3 uMidColor;
        uniform vec3 uBottomColor;
        varying float vY;
        void main() {
            vec3 col = vY > 0.48
                ? mix(uMidColor, uTopColor, (vY - 0.48) / 0.52)
                : mix(uBottomColor, uMidColor, vY / 0.48);
            gl_FragColor = vec4(col, 1.0);
        }
    """

    fun compileProgram(name: String, vertSrc: String, fragSrc: String): Int {
        val vs = compileShader(name, GLES20.GL_VERTEX_SHADER, vertSrc)
        val fs = compileShader(name, GLES20.GL_FRAGMENT_SHADER, fragSrc)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        val status = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "Program link FAILED ($name): ${GLES20.glGetProgramInfoLog(prog)}")
        }
        return prog
    }

    private fun compileShader(name: String, type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, src)
        GLES20.glCompileShader(s)
        val status = IntArray(1)
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val kind = if (type == GLES20.GL_VERTEX_SHADER) "VERT" else "FRAG"
            Log.e(TAG, "Shader compile FAILED ($name/$kind): ${GLES20.glGetShaderInfoLog(s)}")
        }
        return s
    }
}
