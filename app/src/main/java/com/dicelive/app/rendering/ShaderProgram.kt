package com.dicelive.app.rendering

import android.opengl.GLES20

/**
 * Compiles and wraps OpenGL ES 2.0 shader programs for lit 3D geometry and soft drop shadows.
 */
class LitTextureShaderProgram {
    val programId: Int

    val aPosition: Int
    val aNormal: Int
    val aTexCoord: Int

    val uMvpMatrix: Int
    val uModelMatrix: Int
    val uLightDir: Int
    val uCameraPos: Int
    val uTexture: Int
    val uTint: Int
    val uSpecStrength: Int
    val uShininess: Int

    init {
        programId = linkProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        aPosition = GLES20.glGetAttribLocation(programId, "aPosition")
        aNormal = GLES20.glGetAttribLocation(programId, "aNormal")
        aTexCoord = GLES20.glGetAttribLocation(programId, "aTexCoord")

        uMvpMatrix = GLES20.glGetUniformLocation(programId, "uMvpMatrix")
        uModelMatrix = GLES20.glGetUniformLocation(programId, "uModelMatrix")
        uLightDir = GLES20.glGetUniformLocation(programId, "uLightDir")
        uCameraPos = GLES20.glGetUniformLocation(programId, "uCameraPos")
        uTexture = GLES20.glGetUniformLocation(programId, "uTexture")
        uTint = GLES20.glGetUniformLocation(programId, "uTint")
        uSpecStrength = GLES20.glGetUniformLocation(programId, "uSpecStrength")
        uShininess = GLES20.glGetUniformLocation(programId, "uShininess")
    }

    fun use() {
        GLES20.glUseProgram(programId)
    }

    companion object {
        private const val VERTEX_SHADER = """
            uniform mat4 uMvpMatrix;
            uniform mat4 uModelMatrix;

            attribute vec3 aPosition;
            attribute vec3 aNormal;
            attribute vec2 aTexCoord;

            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            varying vec2 vTexCoord;

            void main() {
                vec4 worldPosition = uModelMatrix * vec4(aPosition, 1.0);
                vWorldPos = worldPosition.xyz;
                vWorldNormal = normalize(mat3(uModelMatrix) * aNormal);
                vTexCoord = aTexCoord;
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;

            uniform sampler2D uTexture;
            uniform vec3 uLightDir;
            uniform vec3 uCameraPos;
            uniform vec3 uTint;
            uniform float uSpecStrength;
            uniform float uShininess;

            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            varying vec2 vTexCoord;

            void main() {
                vec4 texColor = texture2D(uTexture, vTexCoord);
                vec3 baseColor = texColor.rgb * uTint;

                vec3 N = normalize(vWorldNormal);
                vec3 L = normalize(uLightDir);
                vec3 V = normalize(uCameraPos - vWorldPos);
                vec3 H = normalize(L + V);

                float ambient = 0.42;
                float diffuse = max(dot(N, L), 0.0) * 0.62;
                float fillLight = max(dot(N, normalize(vec3(-0.5, 0.7, -0.4))), 0.0) * 0.16;
                float spec = pow(max(dot(N, H), 0.0), uShininess) * uSpecStrength;

                vec3 finalColor = baseColor * (ambient + diffuse + fillLight) + vec3(spec);
                gl_FragColor = vec4(finalColor, texColor.a);
            }
        """
    }
}

class ShadowShaderProgram {
    val programId: Int
    val aPosition: Int
    val aTexCoord: Int
    val uMvpMatrix: Int
    val uTexture: Int
    val uAlpha: Int

    init {
        programId = linkProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        aPosition = GLES20.glGetAttribLocation(programId, "aPosition")
        aTexCoord = GLES20.glGetAttribLocation(programId, "aTexCoord")
        uMvpMatrix = GLES20.glGetUniformLocation(programId, "uMvpMatrix")
        uTexture = GLES20.glGetUniformLocation(programId, "uTexture")
        uAlpha = GLES20.glGetUniformLocation(programId, "uAlpha")
    }

    fun use() {
        GLES20.glUseProgram(programId)
    }

    companion object {
        private const val VERTEX_SHADER = """
            uniform mat4 uMvpMatrix;
            attribute vec3 aPosition;
            attribute vec2 aTexCoord;
            varying vec2 vTexCoord;

            void main() {
                vTexCoord = aTexCoord;
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexture;
            uniform float uAlpha;
            varying vec2 vTexCoord;

            void main() {
                vec4 tex = texture2D(uTexture, vTexCoord);
                gl_FragColor = vec4(0.0, 0.0, 0.0, tex.a * uAlpha);
            }
        """
    }
}

private fun compileShader(type: Int, source: String): Int {
    val shader = GLES20.glCreateShader(type)
    GLES20.glShaderSource(shader, source)
    GLES20.glCompileShader(shader)
    val compiled = IntArray(1)
    GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
    if (compiled[0] == 0) {
        val log = GLES20.glGetShaderInfoLog(shader)
        GLES20.glDeleteShader(shader)
        throw IllegalStateException("OpenGL shader compilation failed: $log")
    }
    return shader
}

private fun linkProgram(vertexSource: String, fragmentSource: String): Int {
    val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
    val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
    val program = GLES20.glCreateProgram()
    GLES20.glAttachShader(program, vertexShader)
    GLES20.glAttachShader(program, fragmentShader)
    GLES20.glLinkProgram(program)

    val linked = IntArray(1)
    GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0)
    GLES20.glDeleteShader(vertexShader)
    GLES20.glDeleteShader(fragmentShader)
    if (linked[0] == 0) {
        val log = GLES20.glGetProgramInfoLog(program)
        GLES20.glDeleteProgram(program)
        throw IllegalStateException("OpenGL program link failed: $log")
    }
    return program
}
