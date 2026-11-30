package com.example.scrollfit.camera

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.scrollfit.core.data.CameraChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CameraAvailabilityTest {
    @Test fun singleLensStartsAvailableCamera() {
        assertEquals(CameraChoice.FRONT, resolveCamera(CameraChoice.REAR, setOf(CameraChoice.FRONT)))
        assertEquals(CameraChoice.REAR, resolveCamera(CameraChoice.FRONT, setOf(CameraChoice.REAR)))
        assertEquals(CameraChoice.FRONT, resolveCamera(CameraChoice.FRONT, CameraChoice.entries.toSet()))
        assertNull(resolveCamera(CameraChoice.REAR, emptySet()))
    }
}
