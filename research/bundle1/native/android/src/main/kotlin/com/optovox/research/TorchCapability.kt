package com.optovox.research

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build

data class TorchCapability(val cameraId: String, val hasFlash: Boolean, val maxStrength: Int?)

/// Read-only sample; never opens a camera or enables a torch.
fun readTorchCapabilities(manager: CameraManager): List<TorchCapability> =
    manager.cameraIdList.map { id ->
        val c = manager.getCameraCharacteristics(id)
        val hasFlash = c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        val maxStrength = if (hasFlash && Build.VERSION.SDK_INT >= 33)
            c.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) else null
        TorchCapability(id, hasFlash, maxStrength)
    }
