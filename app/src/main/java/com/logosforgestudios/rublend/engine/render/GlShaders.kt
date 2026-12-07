package com.logosforgestudios.rublend.engine.render

import android.opengl.GLES30
import android.util.Log

/**
 * OpenGL ES 3.0 (#version 300 es) shader library for the RuBlend 3D viewport.
 * Includes Cook-Torrance PBR + multi-mode viewport shader, procedural anti-aliased
 * infinite studio floor grid shader, and unlit overlay shader for gizmos, bones, and vertices.
 */
object GlShaders {

    private const val TAG = "RuBlendShaders"

    const val PBR_VERT = """#version 300 es
precision highp float;

layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aTexCoord;

uniform mat4 uModel;
uniform mat4 uView;
uniform mat4 uProj;
uniform mat3 uNormalMatrix;

out vec3 vWorldPos;
out vec3 vNormal;
out vec3 vViewNormal;
out vec2 vTexCoord;

void main() {
    vec4 worldPos = uModel * vec4(aPosition, 1.0);
    vWorldPos = worldPos.xyz;
    vec3 worldNormal = normalize(uNormalMatrix * aNormal);
    vNormal = worldNormal;
    vViewNormal = normalize(mat3(uView) * worldNormal);
    vTexCoord = aTexCoord;
    gl_Position = uProj * uView * worldPos;
}
"""

    const val PBR_FRAG = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vNormal;
in vec3 vViewNormal;
in vec2 vTexCoord;

uniform vec3 uCameraPos;
uniform vec3 uBaseColor;
uniform float uMetallic;
uniform float uRoughness;
uniform vec3 uEmissionColor;
uniform float uEmissionStrength;
uniform float uAlpha;

// 0 = SOLID, 1 = WIREFRAME, 2 = MATERIAL_PREVIEW / PBR, 3 = MATCAP, 4 = XRAY, 5 = RENDERED
uniform int uShadingMode;
uniform int uSelected;
uniform int uHasTexture;
uniform sampler2D uAlbedoMap;

uniform vec3 uLightDir1;
uniform vec3 uLightColor1;
uniform vec3 uLightDir2;
uniform vec3 uLightColor2;
uniform vec3 uLightDir3;
uniform vec3 uLightColor3;

out vec4 fragColor;

const float PI = 3.14159265359;

float distributionGGX(vec3 N, vec3 H, float roughness) {
    float a = roughness * roughness;
    float a2 = a * a;
    float NdotH = max(dot(N, H), 0.0);
    float NdotH2 = NdotH * NdotH;
    float denom = (NdotH2 * (a2 - 1.0) + 1.0);
    denom = PI * denom * denom;
    return a2 / max(denom, 0.0001);
}

float geometrySchlickGGX(float NdotV, float roughness) {
    float r = roughness + 1.0;
    float k = (r * r) / 8.0;
    return NdotV / max(NdotV * (1.0 - k) + k, 0.0001);
}

float geometrySmith(vec3 N, vec3 V, vec3 L, float roughness) {
    float NdotV = max(dot(N, V), 0.0);
    float NdotL = max(dot(N, L), 0.0);
    return geometrySchlickGGX(NdotV, roughness) * geometrySchlickGGX(NdotL, roughness);
}

vec3 fresnelSchlick(float cosTheta, vec3 F0) {
    return F0 + (1.0 - F0) * pow(clamp(1.0 - cosTheta, 0.0, 1.0), 5.0);
}

vec3 evalCookTorranceLight(
    vec3 N,
    vec3 V,
    vec3 L,
    vec3 radiance,
    vec3 albedo,
    float metallic,
    float roughness,
    vec3 F0
) {
    vec3 H = normalize(V + L);
    float NDF = distributionGGX(N, H, roughness);
    float G = geometrySmith(N, V, L, roughness);
    vec3 F = fresnelSchlick(max(dot(H, V), 0.0), F0);

    vec3 numerator = NDF * G * F;
    float denom = 4.0 * max(dot(N, V), 0.0) * max(dot(N, L), 0.0) + 0.0001;
    vec3 specular = numerator / denom;

    vec3 kS = F;
    vec3 kD = (vec3(1.0) - kS) * (1.0 - metallic);
    float NdotL = max(dot(N, L), 0.0);
    return (kD * albedo / PI + specular) * radiance * NdotL;
}

vec3 acesToneMap(vec3 x) {
    const float a = 2.51;
    const float b = 0.03;
    const float c = 2.43;
    const float d = 0.59;
    const float e = 0.14;
    return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
}

void main() {
    vec3 N = normalize(vNormal);
    if (!gl_FrontFacing) {
        N = -N;
    }
    vec3 V = normalize(uCameraPos - vWorldPos);
    float NdotV = max(dot(N, V), 0.0);
    float rim = pow(1.0 - NdotV, 3.0);

    // Wireframe mode: crisp studio edge tint
    if (uShadingMode == 1) {
        vec3 wireCol = (uSelected == 1)
            ? vec3(1.0, 0.56, 0.14)
            : mix(vec3(0.76, 0.80, 0.86), uBaseColor, 0.25);
        fragColor = vec4(wireCol, 1.0);
        return;
    }

    // Matcap mode: sculptural studio clay/ceramic shading derived from view-space normal
    if (uShadingMode == 3) {
        vec3 vn = normalize(vViewNormal);
        if (!gl_FrontFacing) {
            vn = -vn;
        }
        vec3 keyDir = normalize(vec3(-0.35, 0.55, 0.75));
        vec3 bounceDir = normalize(vec3(0.45, -0.65, 0.55));
        float keyDiff = max(dot(vn, keyDir), 0.0);
        float bounceDiff = max(dot(vn, bounceDir), 0.0);
        vec3 halfVec = normalize(keyDir + vec3(0.0, 0.0, 1.0));
        float spec = pow(max(dot(vn, halfVec), 0.0), 42.0);
        float fresnel = pow(1.0 - max(vn.z, 0.0), 2.6);

        vec3 clayBase = vec3(0.62, 0.34, 0.25);
        vec3 col = clayBase * (0.28 + 0.85 * keyDiff + 0.22 * bounceDiff)
            + vec3(0.95, 0.82, 0.74) * spec * 0.45
            + vec3(0.85, 0.62, 0.50) * fresnel * 0.22;

        if (uSelected == 1) {
            col = mix(col, vec3(1.0, 0.55, 0.12), 0.20 + 0.45 * rim);
        }
        fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
        return;
    }

    // X-Ray mode: translucent studio ghost shading
    if (uShadingMode == 4) {
        vec3 hemi = mix(vec3(0.18, 0.22, 0.28), vec3(0.65, 0.74, 0.88), N.y * 0.5 + 0.5);
        vec3 col = mix(uBaseColor * 0.55 + hemi * 0.45, vec3(0.55, 0.82, 1.0), rim * 0.75);
        if (uSelected == 1) {
            col = mix(col, vec3(1.0, 0.58, 0.14), 0.45 + 0.40 * rim);
        }
        float alpha = clamp(0.24 + rim * 0.42, 0.18, 0.78);
        fragColor = vec4(col, alpha);
        return;
    }

    // Solid mode: fast studio Blinn-Phong + hemisphere ambient
    if (uShadingMode == 0) {
        vec3 solidColor = mix(vec3(0.68, 0.70, 0.74), uBaseColor, 0.35);
        vec3 L1 = normalize(uLightDir1);
        vec3 L2 = normalize(uLightDir2);
        vec3 H1 = normalize(V + L1);

        float diff1 = max(dot(N, L1), 0.0);
        float diff2 = max(dot(N, L2), 0.0);
        float spec1 = pow(max(dot(N, H1), 0.0), 28.0) * 0.22;

        vec3 hemiAmbient = mix(vec3(0.14, 0.15, 0.18), vec3(0.36, 0.39, 0.44), N.y * 0.5 + 0.5);
        vec3 col = solidColor * (hemiAmbient + vec3(0.78) * diff1 + vec3(0.28, 0.32, 0.38) * diff2)
            + vec3(spec1)
            + vec3(0.22, 0.26, 0.32) * rim * 0.35;

        if (uSelected == 1) {
            col = mix(col, vec3(1.0, 0.54, 0.10), 0.18 + 0.55 * rim);
        }
        fragColor = vec4(clamp(col, 0.0, 1.0), uAlpha);
        return;
    }

    // Material Preview (2) & Rendered (5): Full 3-light Cook-Torrance GGX PBR
    vec4 texSample = (uHasTexture != 0) ? texture(uAlbedoMap, vTexCoord) : vec4(1.0);
    vec3 albedoSrgb = uBaseColor * texSample.rgb;
    vec3 albedo = pow(clamp(albedoSrgb, 0.001, 1.0), vec3(2.2));

    float metallic = clamp(uMetallic, 0.0, 1.0);
    float roughness = clamp(uRoughness, 0.045, 1.0);
    vec3 F0 = mix(vec3(0.04), albedo, metallic);

    vec3 Lo = vec3(0.0);
    Lo += evalCookTorranceLight(N, V, normalize(uLightDir1), uLightColor1, albedo, metallic, roughness, F0);
    Lo += evalCookTorranceLight(N, V, normalize(uLightDir2), uLightColor2, albedo, metallic, roughness, F0);
    Lo += evalCookTorranceLight(N, V, normalize(uLightDir3), uLightColor3, albedo, metallic, roughness, F0);

    // Hemisphere studio environment approximation + reflection bounce
    vec3 skyColor = (uShadingMode == 5) ? vec3(0.38, 0.46, 0.62) : vec3(0.45, 0.50, 0.58);
    vec3 groundColor = (uShadingMode == 5) ? vec3(0.10, 0.10, 0.12) : vec3(0.15, 0.15, 0.17);
    vec3 hemiIrradiance = mix(groundColor, skyColor, N.y * 0.5 + 0.5);

    vec3 R = reflect(-V, N);
    vec3 envSpec = mix(groundColor * 1.4, skyColor * 1.6, clamp(R.y * 0.5 + 0.5, 0.0, 1.0));
    vec3 Fenv = fresnelSchlick(NdotV, F0);
    vec3 kDenv = (vec3(1.0) - Fenv) * (1.0 - metallic);
    vec3 ambient = kDenv * albedo * hemiIrradiance + Fenv * envSpec * (1.0 - roughness * 0.72);

    // Studio rim accent + emission
    vec3 rimGlow = mix(vec3(0.18, 0.22, 0.28), albedo, metallic) * rim * 0.25;
    vec3 emission = uEmissionColor * max(uEmissionStrength, 0.0);

    vec3 hdrColor = ambient + Lo + rimGlow + emission;
    vec3 mapped = acesToneMap(hdrColor);
    vec3 gammaColor = pow(mapped, vec3(1.0 / 2.2));

    if (uSelected == 1) {
        gammaColor = mix(gammaColor, vec3(1.0, 0.56, 0.12), 0.14 + 0.58 * rim);
    }

    float finalAlpha = clamp(uAlpha * texSample.a, 0.0, 1.0);
    fragColor = vec4(gammaColor, finalAlpha);
}
"""

    const val GRID_VERT = """#version 300 es
precision highp float;

layout(location = 0) in vec3 aPosition;

uniform mat4 uView;
uniform mat4 uProj;

out vec3 vWorldPos;

void main() {
    vWorldPos = aPosition;
    gl_Position = uProj * uView * vec4(aPosition, 1.0);
}
"""

    const val GRID_FRAG = """#version 300 es
precision highp float;

in vec3 vWorldPos;

uniform vec3 uCameraPos;
uniform float uGridScale;
uniform float uFadeDistance;

out vec4 fragColor;

float computeGridMask(vec2 coord, float scale) {
    vec2 scaled = coord / scale;
    vec2 grid = abs(fract(scaled - 0.5) - 0.5) / max(fwidth(scaled), vec2(0.0001));
    float line = min(grid.x, grid.y);
    return 1.0 - clamp(line, 0.0, 1.0);
}

void main() {
    vec2 coord = vWorldPos.xz;
    float baseScale = max(uGridScale, 0.1);
    float minorMask = computeGridMask(coord, baseScale);
    float majorMask = computeGridMask(coord, baseScale * 5.0);

    // Anti-aliased X (red, z=0) and Z (blue, x=0) primary axes
    vec2 fw = max(fwidth(coord), vec2(0.001));
    float xAxisLine = 1.0 - clamp(abs(coord.y) / (fw.y * 1.65), 0.0, 1.0);
    float zAxisLine = 1.0 - clamp(abs(coord.x) / (fw.x * 1.65), 0.0, 1.0);

    vec3 minorColor = vec3(0.30, 0.32, 0.36);
    vec3 majorColor = vec3(0.44, 0.47, 0.53);
    vec3 xAxisColor = vec3(0.92, 0.25, 0.25);
    vec3 zAxisColor = vec3(0.24, 0.52, 0.96);

    float alpha = max(minorMask * 0.34, majorMask * 0.62);
    vec3 color = mix(minorColor, majorColor, majorMask);

    if (xAxisLine > 0.01) {
        color = mix(color, xAxisColor, xAxisLine);
        alpha = max(alpha, xAxisLine * 0.92);
    }
    if (zAxisLine > 0.01) {
        color = mix(color, zAxisColor, zAxisLine);
        alpha = max(alpha, zAxisLine * 0.92);
    }

    float dist = length(vWorldPos.xz - uCameraPos.xz);
    float fadeDist = max(uFadeDistance, 10.0);
    float radialFade = 1.0 - smoothstep(fadeDist * 0.28, fadeDist, dist);

    // Soft grazing-angle fade to prevent moire near the horizon
    vec3 viewDir = normalize(uCameraPos - vWorldPos);
    float horizonFade = smoothstep(0.02, 0.16, abs(viewDir.y));

    float finalAlpha = alpha * radialFade * horizonFade;
    if (finalAlpha < 0.008) {
        discard;
    }
    fragColor = vec4(color, finalAlpha);
}
"""

    const val GIZMO_VERT = """#version 300 es
precision highp float;

layout(location = 0) in vec3 aPosition;

uniform mat4 uModel;
uniform mat4 uView;
uniform mat4 uProj;
uniform float uPointSize;

void main() {
    gl_Position = uProj * uView * uModel * vec4(aPosition, 1.0);
    gl_PointSize = uPointSize;
}
"""

    const val GIZMO_FRAG = """#version 300 es
precision highp float;

uniform vec4 uColor;
uniform int uIsPoint;

out vec4 fragColor;

void main() {
    if (uIsPoint != 0) {
        vec2 c = gl_PointCoord - vec2(0.5);
        float r2 = dot(c, c);
        if (r2 > 0.25) {
            discard;
        }
        // Subtle dark border on vertex points for crisp readability
        float border = smoothstep(0.16, 0.24, r2);
        vec3 col = mix(uColor.rgb, uColor.rgb * 0.25, border);
        fragColor = vec4(col, uColor.a);
        return;
    }
    fragColor = uColor;
}
"""

    /**
     * Compiles a single GLES 3.0 shader stage and logs detailed compiler output on error.
     */
    fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        if (shader == 0) {
            Log.e(TAG, "Failed to allocate shader object for type=$type")
            return 0
        }
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)

        val compiled = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val infoLog = GLES30.glGetShaderInfoLog(shader)
            val stageName = when (type) {
                GLES30.GL_VERTEX_SHADER -> "VERTEX"
                GLES30.GL_FRAGMENT_SHADER -> "FRAGMENT"
                else -> "TYPE_$type"
            }
            Log.e(TAG, "Shader compile error ($stageName):\n$infoLog")
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    /**
     * Compiles and links a GLES 3.0 vertex + fragment shader program.
     * Returns the program handle, or 0 if compilation or linking fails.
     */
    fun compileProgram(vertSrc: String, fragSrc: String): Int {
        val vertShader = compileShader(GLES30.GL_VERTEX_SHADER, vertSrc)
        if (vertShader == 0) return 0

        val fragShader = compileShader(GLES30.GL_FRAGMENT_SHADER, fragSrc)
        if (fragShader == 0) {
            GLES30.glDeleteShader(vertShader)
            return 0
        }

        val program = GLES30.glCreateProgram()
        if (program == 0) {
            Log.e(TAG, "Failed to allocate GL program")
            GLES30.glDeleteShader(vertShader)
            GLES30.glDeleteShader(fragShader)
            return 0
        }

        GLES30.glAttachShader(program, vertShader)
        GLES30.glAttachShader(program, fragShader)
        GLES30.glLinkProgram(program)

        val linked = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, linked, 0)

        // Detach and delete intermediate shader objects once linked
        GLES30.glDetachShader(program, vertShader)
        GLES30.glDetachShader(program, fragShader)
        GLES30.glDeleteShader(vertShader)
        GLES30.glDeleteShader(fragShader)

        if (linked[0] == 0) {
            val infoLog = GLES30.glGetProgramInfoLog(program)
            Log.e(TAG, "Program link error:\n$infoLog")
            GLES30.glDeleteProgram(program)
            return 0
        }
        return program
    }
}
