package com.example.scrollfit.camera

import androidx.camera.core.CameraSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.scrollfit.core.data.CameraChoice

internal sealed interface CameraAvailability {
    data object Loading : CameraAvailability
    data object Failed : CameraAvailability
    data class Available(val lenses: Set<CameraChoice>) : CameraAvailability
}

internal fun resolveCamera(preferred: CameraChoice, lenses: Set<CameraChoice>): CameraChoice? =
    preferred.takeIf { it in lenses } ?: lenses.firstOrNull()

/** Refreshes availability on permission changes, retry, and each return to the foreground. */
@Composable
internal fun rememberCameraAvailability(permission: Boolean, retry: Int): CameraAvailability {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var resumeGeneration by remember(owner) { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeGeneration++
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    var availability by remember(context, permission, retry, resumeGeneration) {
        mutableStateOf<CameraAvailability>(CameraAvailability.Loading)
    }
    DisposableEffect(context, permission, retry, resumeGeneration) {
        var active = true
        availability = CameraAvailability.Loading
        if (permission) {
            try {
                val future = ProcessCameraProvider.getInstance(context)
                future.addListener({
                    if (active) {
                        availability = try {
                            val provider = future.get()
                            val lenses = buildSet {
                                if (provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) add(CameraChoice.FRONT)
                                if (provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) add(CameraChoice.REAR)
                            }
                            CameraAvailability.Available(lenses)
                        } catch (_: Exception) {
                            CameraAvailability.Failed
                        }
                    }
                }, ContextCompat.getMainExecutor(context))
            } catch (_: Exception) {
                availability = CameraAvailability.Failed
            }
        }
        onDispose { active = false }
    }
    return availability
}
