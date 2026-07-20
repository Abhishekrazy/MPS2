package com.armsx2.hardware

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import androidx.compose.runtime.mutableStateOf
import com.armsx2.runtime.MainActivityRuntime
import com.armsx2.ui.InGameOverlay

/**
 * Thermal awareness via [PowerManager]'s thermal-headroom API (API 29+).
 *
 * Lifecycle is tied to the emulation VM: [onVmStarted] / [onVmStopped] are
 * called from MainActivityRuntime's VM run-loop (game and BIOS boots), so the
 * listener is only registered while a game is actually running. Current level
 * is Compose-observable ([level]) for the pause-menu status chip.
 *
 * Thermal safeguard (opt-in, pref `ui.thermalSafeguard`, default off): when the
 * system reports THERMAL_STATUS_SEVERE or worse, the internal upscale multiplier
 * is dropped one step (floor at 1x native) through [InGameOverlay.saveSettings] —
 * the same write path the in-game Renderer tab uses, so it applies live. The
 * user's original value is restored once the status falls back to Light/Nominal.
 * If the user changes the multiplier themselves while throttled, the restore is
 * skipped so their manual choice wins.
 */
object ThermalMonitor {

    enum class Level { UNKNOWN, NOMINAL, LIGHT, MODERATE, SEVERE, CRITICAL }

    /** Latest reported thermal level. UNKNOWN until the first callback (or pre-29). */
    val level = mutableStateOf(Level.UNKNOWN)

    /** True while the safeguard has the upscale multiplier clamped down. */
    val safeguardActive = mutableStateOf(false)

    private val mainHandler = Handler(Looper.getMainLooper())

    private var powerManager: PowerManager? = null
    private var listener: PowerManager.OnThermalStatusChangedListener? = null
    /** The upscale multiplier the user had before the safeguard clamped it. */
    private var savedUpscale: Float? = null

    private val supported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    /** Start observing thermal status. Idempotent. Call when a VM boots. */
    @Synchronized
    fun onVmStarted() {
        if (!supported || listener != null) return
        val context = MainActivityRuntime.instance?.applicationContext ?: return
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        val l = PowerManager.OnThermalStatusChangedListener { status ->
            mainHandler.post { onThermalStatus(status) }
        }
        powerManager = pm
        listener = l
        runCatching {
            pm.addThermalStatusListener(l)
            // Seed the current status so the chip/safeguard don't wait for a change.
            onThermalStatus(pm.currentThermalStatus)
        }.onFailure {
            listener = null
            powerManager = null
        }
    }

    /** Stop observing and restore any safeguard-clamped resolution. Idempotent. */
    @Synchronized
    fun onVmStopped() {
        val pm = powerManager
        val l = listener
        if (pm != null && l != null) {
            runCatching { pm.removeThermalStatusListener(l) }
        }
        listener = null
        powerManager = null
        level.value = Level.UNKNOWN
        restoreUpscale()
    }

    private fun onThermalStatus(status: Int) {
        val newLevel = when (status) {
            PowerManager.THERMAL_STATUS_NONE -> Level.NOMINAL
            PowerManager.THERMAL_STATUS_LIGHT -> Level.LIGHT
            PowerManager.THERMAL_STATUS_MODERATE -> Level.MODERATE
            PowerManager.THERMAL_STATUS_SEVERE -> Level.SEVERE
            PowerManager.THERMAL_STATUS_CRITICAL,
            PowerManager.THERMAL_STATUS_EMERGENCY,
            PowerManager.THERMAL_STATUS_SHUTDOWN -> Level.CRITICAL
            else -> Level.UNKNOWN
        }
        level.value = newLevel
        if (!safeguardEnabled()) return
        when (newLevel) {
            Level.SEVERE, Level.CRITICAL -> clampUpscale()
            Level.NOMINAL, Level.LIGHT -> restoreUpscale()
            else -> Unit // MODERATE: hold whatever state we're in — no flapping.
        }
    }

    private fun safeguardEnabled(): Boolean =
        runCatching { MainActivityRuntime.prefs.getBoolean("ui.thermalSafeguard", false) }
            .getOrDefault(false)

    /** Drop the upscale multiplier one step (1x steps, floor at 1x native). */
    private fun clampUpscale() {
        val current = InGameOverlay.settingsState.value.upscaleFloat
        if (savedUpscale == null) savedUpscale = current
        val reduced = (current - 1.0f).coerceAtLeast(1.0f)
        if (reduced == current) return // already at native — nothing left to give
        safeguardActive.value = true
        InGameOverlay.saveSettings(InGameOverlay.settingsState.value.copy(upscaleFloat = reduced))
    }

    /** Restore the pre-clamp multiplier, unless the user picked a new one in the meantime. */
    private fun restoreUpscale() {
        val original = savedUpscale ?: return
        savedUpscale = null
        safeguardActive.value = false
        // Only restore if the current value is still a safeguard clamp of `original`
        // (i.e. the user didn't change resolution themselves while throttled).
        val current = InGameOverlay.settingsState.value.upscaleFloat
        if (current < original) {
            InGameOverlay.saveSettings(InGameOverlay.settingsState.value.copy(upscaleFloat = original))
        }
    }
}
