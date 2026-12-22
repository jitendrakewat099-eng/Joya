package com.Lia.assistant.ui.fx

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.Lia.assistant.data.NovaOrbState

/**
 * Disabled per user request: no edge glow or lighting effects on screen.
 */
@Composable
fun ListeningEdgeGlowBorder(
    state: NovaOrbState,
    active: Boolean,
    amplitude: Float = 0f,
    modifier: Modifier = Modifier
) {
    // Intentionally empty to keep the screen clean and plain.
}

@Composable
fun ListeningEdgeGlowDialogHost(
    state: NovaOrbState,
    active: Boolean,
    amplitude: Float = 0f
) {
    // Intentionally empty to keep the screen clean and plain.
}
