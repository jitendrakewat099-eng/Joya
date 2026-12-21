package com.Lia.assistant.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder

object FlavorRoutes {
    const val ACCESSIBILITY_DISCLOSURE = "accessibility_disclosure"
    const val HAS_ACCESSIBILITY_FEATURES = false
}

fun NavGraphBuilder.registerAccessibilityDisclosureRoute(onBack: () -> Unit) {
    // No accessibility disclosure route in Play flavor.
}

@Composable
fun FlavorAccessibilitySettingsRows(onOpenDisclosure: () -> Unit) {
    // No accessibility settings rows in Play flavor.
}
