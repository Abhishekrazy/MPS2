package com.armsx2.hardware

import android.os.Build
import com.armsx2.DeviceTier
import com.armsx2.GpuInfo

/**
 * Runtime device-capability detection: SoC vendor + GPU family classification
 * and a per-family recommended renderer profile.
 *
 * Sources, in decreasing order of reliability:
 *  - GL_RENDERER from the system driver (via [GpuInfo.rendererName]) — the most
 *    reliable GPU family signal, since it names the actual GPU.
 *  - [Build.SOC_MODEL] / [Build.SOC_MANUFACTURER] (API 31+), [Build.HARDWARE]
 *    and [Build.BOARD] — SoC identity hints, matched against a known-model table.
 *
 * IMPORTANT: the known-model table and the per-family recommendations below are
 * a STARTING POINT to be validated on real hardware. They feed UI recommendations
 * only — nothing here force-changes user settings.
 */
object DeviceCapabilities {

    enum class GpuFamily { ADRENO, MALI, XCLIPSE, POWERVR, UNKNOWN }

    enum class SocVendor { QUALCOMM, MEDIATEK, SAMSUNG, GOOGLE, UNKNOWN }

    /** Coarse default-upscale suggestion, layered over [DeviceTier]. */
    enum class UpscaleTier(val multiplier: Float) {
        LOW(1.0f),       // native
        MEDIUM(2.0f),
        HIGH(3.0f),
    }

    data class Info(
        val socVendor: SocVendor,
        val gpuFamily: GpuFamily,
        /** Raw SoC id (Build.SOC_MODEL / HARDWARE), e.g. "SM8650". */
        val socModel: String,
        /** Raw GL renderer string if probed, e.g. "Adreno (TM) 750". */
        val glRenderer: String?,
        /** Matched known-model label (e.g. "Snapdragon 8 Gen 3"), or null. */
        val knownModel: String?,
        val recommendation: Recommendation,
    )

    data class Recommendation(
        /** Preferred renderer id, matching Settings.renderer: "vulkan" or "opengl". */
        val renderer: String,
        val upscaleTier: UpscaleTier,
        /** Short human-readable driver quirk notes. */
        val notes: String,
    )

    // ---- Known SoC model table (starting table — validate on real hardware) ----
    // Keyed by lowercase Build.SOC_MODEL / HARDWARE substring.
    private data class KnownSoc(
        val match: String,
        val vendor: SocVendor,
        val gpu: GpuFamily,
        val label: String,
        val tier: UpscaleTier,
    )

    private val KNOWN_SOCS = listOf(
        // Qualcomm Snapdragon 8-series (Adreno)
        KnownSoc("sm8750", SocVendor.QUALCOMM, GpuFamily.ADRENO, "Snapdragon 8 Elite", UpscaleTier.HIGH),
        KnownSoc("sm8650", SocVendor.QUALCOMM, GpuFamily.ADRENO, "Snapdragon 8 Gen 3", UpscaleTier.HIGH),
        KnownSoc("sm8550", SocVendor.QUALCOMM, GpuFamily.ADRENO, "Snapdragon 8 Gen 2", UpscaleTier.HIGH),
        KnownSoc("sm8475", SocVendor.QUALCOMM, GpuFamily.ADRENO, "Snapdragon 8+ Gen 1", UpscaleTier.MEDIUM),
        KnownSoc("sm8450", SocVendor.QUALCOMM, GpuFamily.ADRENO, "Snapdragon 8 Gen 1", UpscaleTier.MEDIUM),
        KnownSoc("sm8350", SocVendor.QUALCOMM, GpuFamily.ADRENO, "Snapdragon 888", UpscaleTier.MEDIUM),
        // MediaTek Dimensity flagships (Mali)
        KnownSoc("mt6991", SocVendor.MEDIATEK, GpuFamily.MALI, "Dimensity 9400", UpscaleTier.HIGH),
        KnownSoc("mt6989", SocVendor.MEDIATEK, GpuFamily.MALI, "Dimensity 9300", UpscaleTier.HIGH),
        KnownSoc("mt6985", SocVendor.MEDIATEK, GpuFamily.MALI, "Dimensity 9200", UpscaleTier.MEDIUM),
        KnownSoc("mt6983", SocVendor.MEDIATEK, GpuFamily.MALI, "Dimensity 9000", UpscaleTier.MEDIUM),
        // Samsung Exynos with Xclipse (AMD RDNA)
        KnownSoc("s5e9945", SocVendor.SAMSUNG, GpuFamily.XCLIPSE, "Exynos 2400 (Xclipse 940)", UpscaleTier.HIGH),
        KnownSoc("s5e9925", SocVendor.SAMSUNG, GpuFamily.XCLIPSE, "Exynos 2200 (Xclipse 920)", UpscaleTier.MEDIUM),
        // Samsung Exynos with Mali
        KnownSoc("s5e9955", SocVendor.SAMSUNG, GpuFamily.MALI, "Exynos 2500", UpscaleTier.HIGH),
        KnownSoc("s5e9900", SocVendor.SAMSUNG, GpuFamily.MALI, "Exynos 2100", UpscaleTier.MEDIUM),
        KnownSoc("s5e9825", SocVendor.SAMSUNG, GpuFamily.MALI, "Exynos 9825", UpscaleTier.LOW),
        // Google Tensor (Mali; TPU SoCs, Pixel 6–9)
        KnownSoc("zumapro", SocVendor.GOOGLE, GpuFamily.MALI, "Tensor G4 (Pixel 9)", UpscaleTier.MEDIUM),
        KnownSoc("zuma", SocVendor.GOOGLE, GpuFamily.MALI, "Tensor G3 (Pixel 8)", UpscaleTier.MEDIUM),
        KnownSoc("gs201", SocVendor.GOOGLE, GpuFamily.MALI, "Tensor G2 (Pixel 7)", UpscaleTier.LOW),
        KnownSoc("gs101", SocVendor.GOOGLE, GpuFamily.MALI, "Tensor G1 (Pixel 6)", UpscaleTier.LOW),
    )

    /** Probe the device and classify. Cheap and safe to call on a UI thread
     *  ([GpuInfo.rendererName] caches its EGL probe). [context] is only used for
     *  the [DeviceTier] low-end RAM/cores check. */
    fun detect(context: android.content.Context): Info {
        val gl = GpuInfo.rendererName()
        val socModel = socModelString()
        val known = matchKnownSoc(socModel)

        val gpuFamily = detectGpuFamily(gl, known)
        val socVendor = known?.vendor ?: detectSocVendor(socModel, gl)
        val recommendation = recommend(socVendor, gpuFamily, known, DeviceTier.isLowEnd(context))
        return Info(
            socVendor = socVendor,
            gpuFamily = gpuFamily,
            socModel = known?.label ?: socModel,
            glRenderer = gl,
            knownModel = known?.label,
            recommendation = recommendation,
        )
    }

    private fun socModelString(): String = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            (Build.SOC_MODEL ?: Build.HARDWARE ?: "unknown").lowercase()
        else
            (Build.HARDWARE ?: "unknown").lowercase()
    } catch (_: Throwable) {
        "unknown"
    }

    private fun matchKnownSoc(socModel: String): KnownSoc? =
        KNOWN_SOCS.firstOrNull { socModel.contains(it.match) }

    private fun detectGpuFamily(gl: String?, known: KnownSoc?): GpuFamily {
        // GL renderer names the actual GPU — trust it over the SoC table.
        if (gl != null) {
            val g = gl.lowercase()
            when {
                g.contains("adreno") -> return GpuFamily.ADRENO
                g.contains("xclipse") -> return GpuFamily.XCLIPSE
                g.contains("mali") -> return GpuFamily.MALI
                g.contains("powervr") || g.contains("imagination") -> return GpuFamily.POWERVR
            }
        }
        return known?.gpu ?: GpuFamily.UNKNOWN
    }

    private fun detectSocVendor(socModel: String, gl: String?): SocVendor {
        val sm = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                (Build.SOC_MANUFACTURER ?: "").lowercase() else ""
        } catch (_: Throwable) { "" }
        return when {
            sm.contains("qualcomm") || socModel.startsWith("sm") || socModel.contains("qcom") ||
                socModel.contains("kalama") || socModel.contains("pineapple") ||
                socModel.contains("taro") || socModel.contains("lahaina") -> SocVendor.QUALCOMM
            sm.contains("mediatek") || socModel.startsWith("mt") -> SocVendor.MEDIATEK
            sm.contains("samsung") || socModel.startsWith("s5e") || socModel.contains("exynos") ||
                socModel.contains("erd") -> SocVendor.SAMSUNG
            sm.contains("google") || socModel.contains("tensor") || socModel.startsWith("gs") ||
                socModel.contains("zuma") -> SocVendor.GOOGLE
            // Fall back to the GPU family as a vendor hint.
            gl?.contains("Adreno", ignoreCase = true) == true -> SocVendor.QUALCOMM
            gl?.contains("Mali", ignoreCase = true) == true -> SocVendor.UNKNOWN
            else -> SocVendor.UNKNOWN
        }
    }

    /**
     * Per-family recommended profile. STARTING TABLE — validate on real hardware.
     * Upscale tier takes the known-SoC entry when matched; otherwise it falls back
     * to a family default, pulled down one notch when [DeviceTier] flags the device
     * as low-end by RAM/cores.
     */
    private fun recommend(
        vendor: SocVendor,
        gpu: GpuFamily,
        known: KnownSoc?,
        isLowEnd: Boolean,
    ): Recommendation {
        val base: Recommendation = when {
            // Snapdragon/Adreno: Vulkan is the primary path (Turnip custom drivers
            // via adrenotools). Native GL driver on Adreno is comparatively weak.
            gpu == GpuFamily.ADRENO -> Recommendation(
                renderer = "vulkan",
                upscaleTier = known?.tier ?: UpscaleTier.MEDIUM,
                notes = "Vulkan preferred. Consider a Turnip custom driver (GPU Driver section) on Adreno 6xx/7xx; 8xx is fine on the system driver.",
            )
            // Xclipse (AMD RDNA): framebuffer-fetch path is broken (see gpuProfile
            // notes in RendererTab); Vulkan is the better-supported renderer.
            gpu == GpuFamily.XCLIPSE -> Recommendation(
                renderer = "vulkan",
                upscaleTier = known?.tier ?: UpscaleTier.MEDIUM,
                notes = "Vulkan preferred. Framebuffer-fetch blending is forced off natively (broken RDNA path) — expect a small perf cost in blend-heavy games.",
            )
            // Mali (MediaTek / Exynos / Tensor): Vulkan works; native GLES driver is
            // often buggy, so if Vulkan misbehaves try OpenGL via ANGLE, not native GL.
            gpu == GpuFamily.MALI -> Recommendation(
                renderer = "vulkan",
                upscaleTier = known?.tier ?: UpscaleTier.MEDIUM,
                notes = when (vendor) {
                    SocVendor.MEDIATEK -> "Vulkan preferred. If Vulkan glitches, use OpenGL with ANGLE (native Mali GLES is buggy). No dual-source blend — fbfetch costs extra barriers."
                    SocVendor.GOOGLE -> "Vulkan preferred. Tensor Mali-G7xx/G5xx drivers are conservative — try ANGLE for OpenGL if Vulkan has issues."
                    else -> "Vulkan preferred. If Vulkan glitches, use OpenGL with ANGLE rather than the native Mali GLES driver."
                },
            )
            gpu == GpuFamily.POWERVR -> Recommendation(
                renderer = "opengl",
                upscaleTier = UpscaleTier.LOW,
                notes = "PowerVR Vulkan drivers are unreliable for this workload — OpenGL (try ANGLE) is the safer starting point.",
            )
            else -> Recommendation(
                renderer = "auto",
                upscaleTier = UpscaleTier.MEDIUM,
                notes = "Unrecognized GPU — start on Auto and prefer Vulkan unless you see rendering corruption.",
            )
        }
        // Low-end devices (per DeviceTier: low RAM / few cores) drop one notch.
        val tier = if (isLowEnd) downgrade(base.upscaleTier) else base.upscaleTier
        return base.copy(upscaleTier = tier)
    }

    private fun downgrade(tier: UpscaleTier): UpscaleTier = when (tier) {
        UpscaleTier.HIGH -> UpscaleTier.MEDIUM
        else -> UpscaleTier.LOW
    }

    /** Short display label like "Snapdragon 8 Gen 3 · Adreno". */
    fun summaryLabel(info: Info): String {
        val gpu = when (info.gpuFamily) {
            GpuFamily.ADRENO -> "Adreno"
            GpuFamily.MALI -> "Mali"
            GpuFamily.XCLIPSE -> "Xclipse (AMD RDNA)"
            GpuFamily.POWERVR -> "PowerVR"
            GpuFamily.UNKNOWN -> "Unknown GPU"
        }
        return "${info.socModel} · $gpu"
    }
}
