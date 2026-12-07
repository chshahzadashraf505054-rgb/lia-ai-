package com.Lia.assistant.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController

object FlavorRoutes {
    const val hasDirectAccessibilityFeature = false
    const val ACCESSIBILITY_DISCLOSURE = "accessibility_disclosure"
}

fun NavGraphBuilder.registerAccessibilityDisclosureRoute(navController: NavHostController) {
    // Not included in Google Play flavor
}

@Composable
fun AccessibilitySettingsRows(onOpenDisclosure: () -> Unit) {
    // Not included in Google Play flavor
}
