package com.Lia.assistant.ui.navigation

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.Lia.assistant.action.NovaAccessibilityService
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaSettingsRow
import com.Lia.assistant.ui.components.NovaTopBar
import com.Lia.assistant.ui.theme.LocalNovaColors

object FlavorRoutes {
    const val hasDirectAccessibilityFeature = true
    const val ACCESSIBILITY_DISCLOSURE = "accessibility_disclosure"
}

fun NavGraphBuilder.registerAccessibilityDisclosureRoute(navController: NavHostController) {
    composable(FlavorRoutes.ACCESSIBILITY_DISCLOSURE) {
        val ctx = LocalContext.current
        val colors = LocalNovaColors.current
        val enabled = NovaAccessibilityService.isEnabled(ctx)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            NovaTopBar(
                title = "Screen Control Access",
                onBack = { navController.popBackStack() }
            )
            NovaGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "How Accessibility Is Used",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Lia uses Android Accessibility only when you ask her to read the screen, tap buttons, type into fields, scroll, or assist with social and WhatsApp workflows. No screen contents are stored or sent unless an active voice command requests it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    Text(
                        text = if (enabled) "Status: Enabled" else "Status: Disabled",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (enabled) colors.success else colors.warning
                    )
                }
            }
            NovaButton(
                text = "Open Accessibility Settings",
                onClick = {
                    ctx.startActivity(
                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_accessibility_settings_button")
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun AccessibilitySettingsRows(onOpenDisclosure: () -> Unit) {
    val ctx = LocalContext.current
    val enabled = NovaAccessibilityService.isEnabled(ctx)
    NovaSettingsRow(
        icon = Icons.Rounded.AccessibilityNew,
        title = "Screen Control (Accessibility)",
        subtitle = if (enabled) "Enabled for hands-free tap & read" else "Tap to review disclosure & enable",
        value = if (enabled) "On" else "Off",
        onClick = onOpenDisclosure,
        modifier = Modifier.testTag("accessibility_settings_row")
    )
}
