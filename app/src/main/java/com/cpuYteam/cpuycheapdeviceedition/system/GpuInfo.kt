package com.cpuYteam.cpuycheapdeviceedition.system

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import com.cpuYteam.cpuycheapdeviceedition.R

/**
 * The counterpart to the iOS `MTLCreateSystemDefaultDevice()` lookups (GPU name, family,
 * ray-tracing support).
 *
 * Android has no equivalent one-liner: the renderer string only exists once an EGL context is
 * current, so this spins up a 1×1 off-screen pbuffer, reads the strings, and tears it down again.
 * The result is cached — it never changes for the life of the process.
 */
object GpuInfo {

    data class Info(
        val renderer: String,
        val vendor: String,
        val glVersion: String,
        val glslVersion: String,
        val maxTextureSize: Int,
        val extensionCount: Int,
        /** True when the driver advertises the ray-query extension. */
        val rayTracing: Boolean,
        val computeShaders: Boolean,
    )

    @Volatile
    private var cached: Info? = null

    /** Call off the main thread — creating a GL context takes a few milliseconds. */
    fun query(context: Context): Info? {
        cached?.let { return it }
        val info = runCatching { queryUncached(context) }.getOrNull()
        if (info != null) cached = info
        return info
    }

    private fun queryUncached(context: Context): Info? {
        // Driver strings are never translated; this only stands in when one comes back blank.
        val unavailable = context.getString(R.string.common_unavailable)
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) return null

        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) return null

        var context = EGL14.EGL_NO_CONTEXT
        var surface = EGL14.EGL_NO_SURFACE
        try {
            val configAttributes = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val configCount = IntArray(1)
            if (!EGL14.eglChooseConfig(display, configAttributes, 0, configs, 0, 1, configCount, 0) ||
                configCount[0] == 0
            ) {
                return null
            }

            context = EGL14.eglCreateContext(
                display,
                configs[0],
                EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE),
                0,
            )
            if (context == EGL14.EGL_NO_CONTEXT) return null

            surface = EGL14.eglCreatePbufferSurface(
                display,
                configs[0],
                intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE),
                0,
            )
            if (surface == EGL14.EGL_NO_SURFACE) return null
            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) return null

            val extensions = GLES20.glGetString(GLES20.GL_EXTENSIONS).orEmpty()
            val maxTexture = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxTexture, 0)
            val glVersion = GLES20.glGetString(GLES20.GL_VERSION).orEmpty()

            return Info(
                renderer = GLES20.glGetString(GLES20.GL_RENDERER).orEmpty().ifBlank { unavailable },
                vendor = GLES20.glGetString(GLES20.GL_VENDOR).orEmpty().ifBlank { unavailable },
                glVersion = glVersion.ifBlank { unavailable },
                glslVersion = GLES20.glGetString(GLES20.GL_SHADING_LANGUAGE_VERSION)
                    .orEmpty().ifBlank { unavailable },
                maxTextureSize = maxTexture[0],
                extensionCount = extensions.split(" ").count { it.isNotBlank() },
                rayTracing = extensions.contains("GL_EXT_ray_query") ||
                    extensions.contains("ray_tracing", ignoreCase = true),
                computeShaders = glVersion.contains("OpenGL ES 3.1") ||
                    glVersion.contains("OpenGL ES 3.2"),
            )
        } finally {
            if (context != EGL14.EGL_NO_CONTEXT) {
                EGL14.eglMakeCurrent(
                    display,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_CONTEXT,
                )
                if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                EGL14.eglDestroyContext(display, context)
            }
            EGL14.eglTerminate(display)
        }
    }

    /** "3.2" — the OpenGL ES version the device declares, cheap to read (no GL context needed). */
    fun declaredGlEsVersion(context: Context): String {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return am.deviceConfigurationInfo.glEsVersion ?: "Unknown"
    }

    /** "1.3" if the device supports Vulkan, else null. */
    fun vulkanVersion(context: Context): String? {
        val feature = context.packageManager.systemAvailableFeatures
            .firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }
            ?: return null
        val encoded = feature.version
        val major = (encoded shr 22) and 0x7F
        val minor = (encoded shr 12) and 0x3FF
        return "$major.$minor"
    }

    /** Vulkan compute/graphics capability level, e.g. 1 or 0 — null when Vulkan is absent. */
    fun vulkanComputeLevel(context: Context): Int? =
        context.packageManager.systemAvailableFeatures
            .firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_COMPUTE }
            ?.version
}
