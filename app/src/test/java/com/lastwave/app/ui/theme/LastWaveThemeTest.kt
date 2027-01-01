package com.lastwave.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LastWaveThemeTest {

    @Test
    fun lastWaveDarkScheme_usesBrandColors() {
        val scheme = Md3SchemeBuilder.buildLastWaveDarkScheme(amoled = false)

        assertThat(scheme.primary).isEqualTo(Color(0xFFFFB1D0))
        assertThat(scheme.onPrimary).isEqualTo(Color(0xFF311B2A))
        assertThat(scheme.surface).isEqualTo(Color(0xFF311B2A))
        assertThat(scheme.background).isEqualTo(Color(0xFF1B111A))
    }

    @Test
    fun lastWaveDarkScheme_amoled_pureBlackSurfaces() {
        val scheme = Md3SchemeBuilder.buildLastWaveDarkScheme(amoled = true)

        assertThat(scheme.primary).isEqualTo(Color(0xFFFFB1D0))
        assertThat(scheme.onPrimary).isEqualTo(Color(0xFF311B2A))
        assertThat(scheme.background).isEqualTo(Color.Black)
        assertThat(scheme.surface).isEqualTo(Color.Black)
        assertThat(scheme.surfaceContainerLowest).isEqualTo(Color.Black)
        assertThat(scheme.surfaceContainerLow).isEqualTo(Color.Black)
    }

    @Test
    fun lastWaveLightScheme_usesBrandHighlights() {
        val scheme = Md3SchemeBuilder.buildLastWaveLightScheme()

        assertThat(scheme.onPrimaryContainer).isEqualTo(Color(0xFF311B2A))
        assertThat(scheme.inversePrimary).isEqualTo(Color(0xFFFFB1D0))
        assertThat(scheme.inverseSurface).isEqualTo(Color(0xFF311B2A))
    }
}
