package com.Lia.assistant.ui.screens.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.data.NovaOrbStyle
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.fx.LiaOrb3D
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.alpha
import com.Lia.assistant.ui.theme.InstrumentSerifFamily
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.nightSky
import kotlinx.coroutines.launch

private data class OnboardingPage(
    val title: String,
    val subtitle: String,
    val orbState: NovaOrbState,
    val orbStyle: NovaOrbStyle
)

@Composable
fun OnboardingScreen(
    assistantName: String,
    onFinish: () -> Unit
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val scope = rememberCoroutineScope()

    val context = LocalContext.current
    var permRefreshTick by remember { mutableIntStateOf(0) }
    val requiredPerms = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.CALL_PHONE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permRefreshTick++
    }

    val pages = listOf(
        OnboardingPage(
            title = "Meet $assistantName",
            subtitle = "A voice-first companion that listens and replies in Hindi, Hinglish, or English.",
            orbState = NovaOrbState.IDLE,
            orbStyle = NovaOrbStyle.NOVA
        ),
        OnboardingPage(
            title = "Real-time & natural",
            subtitle = "Speak freely and interrupt anytime — full-duplex conversation with echo guard.",
            orbState = NovaOrbState.LISTENING,
            orbStyle = NovaOrbStyle.AURORA
        ),
        OnboardingPage(
            title = "10+ personalities, your vibe",
            subtitle = "Switch between Sassy Zoya, Girlfriend Mode, Friendly, Developer, and more.",
            orbState = NovaOrbState.SPEAKING,
            orbStyle = NovaOrbStyle.ARCHER
        ),
        OnboardingPage(
            title = "Forge 3D websites by voice",
            subtitle = "Say “ek cafe ki website banao” and watch a live animated website stream into view.",
            orbState = NovaOrbState.THINKING,
            orbStyle = NovaOrbStyle.ENERGY
        ),
        OnboardingPage(
            title = "Permissions Onboarding",
            subtitle = "Grant mic, contacts, phone & notifications so $assistantName can work hands-free.",
            orbState = NovaOrbState.IDLE,
            orbStyle = NovaOrbStyle.GLASS
        )
    )

    val pagerState = rememberPagerState(pageCount = { pages.size })

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(colors.accent)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = NovaSpacing.xl, vertical = NovaSpacing.lg)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            NovaButton(
                text = "Skip",
                onClick = onFinish,
                style = NovaButtonStyle.TEXT,
                testTag = "onboarding_skip_button"
            )
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f)
        ) { pageIndex ->
            val page = pages[pageIndex]
            val pageOffset = (pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (!reducedMotion) {
                            translationX = pageOffset * -120f
                        }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier.size(240.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when (pageIndex) {
                        0 -> {
                            LiaOrb3D(
                                state = page.orbState,
                                size = 230.dp,
                                amplitude = 0.14f,
                                style = page.orbStyle,
                                assistantName = assistantName
                            )
                        }
                        1 -> {
                            LiaOrb3D(
                                state = page.orbState,
                                size = 188.dp,
                                amplitude = 0.24f,
                                style = page.orbStyle,
                                assistantName = assistantName,
                                modifier = Modifier.offset(x = (-18).dp, y = (-10).dp)
                            )
                            Box(
                                modifier = Modifier
                                    .offset(x = 76.dp, y = (-58).dp)
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(colors.lagoon.copy(alpha = 0.72f))
                            )
                        }
                        2 -> {
                            LiaOrb3D(
                                state = page.orbState,
                                size = 156.dp,
                                amplitude = 0.36f,
                                style = page.orbStyle,
                                assistantName = assistantName,
                                modifier = Modifier
                                    .offset(x = (-42).dp, y = (-6).dp)
                                    .alpha(0.58f)
                            )
                            LiaOrb3D(
                                state = NovaOrbState.IDLE,
                                size = 156.dp,
                                amplitude = 0.24f,
                                style = NovaOrbStyle.NOVA,
                                assistantName = assistantName,
                                modifier = Modifier
                                    .offset(x = 42.dp, y = 10.dp)
                                    .alpha(0.58f)
                            )
                        }
                        else -> {
                            Canvas(modifier = Modifier.size(234.dp)) {
                                drawCircle(
                                    color = colors.accent.copy(alpha = 0.55f),
                                    radius = size.minDimension * 0.46f,
                                    style = Stroke(width = 3.dp.toPx())
                                )
                                drawCircle(
                                    color = colors.lotus.copy(alpha = 0.28f),
                                    radius = size.minDimension * 0.41f,
                                    style = Stroke(width = 1.5.dp.toPx())
                                )
                            }
                            LiaOrb3D(
                                state = page.orbState,
                                size = 186.dp,
                                amplitude = 0.18f,
                                style = page.orbStyle,
                                assistantName = assistantName
                            )
                        }
                    }
                }
                Spacer(Modifier.height(NovaSpacing.xxl))
                Text(
                    text = page.title,
                    fontFamily = InstrumentSerifFamily,
                    fontStyle = FontStyle.Normal,
                    style = MaterialTheme.typography.displayMedium,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(NovaSpacing.md))
                Text(
                    text = page.subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )
                if (pageIndex == pages.lastIndex) {
                    Spacer(Modifier.height(NovaSpacing.lg))
                    val tick = permRefreshTick // trigger recomposition after launcher callback
                    val permLabels = remember(tick) {
                        buildList {
                            add(Manifest.permission.RECORD_AUDIO to "Microphone (Live voice & wake word)")
                            add(Manifest.permission.READ_CONTACTS to "Contacts (Smart calling & WhatsApp)")
                            add(Manifest.permission.CALL_PHONE to "Phone (Direct ACTION_CALL dialing)")
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                add(Manifest.permission.POST_NOTIFICATIONS to "Notifications (24/7 foreground service)")
                            }
                        }
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        permLabels.forEach { (perm, label) ->
                            val granted = ContextCompat.checkSelfPermission(context, perm) ==
                                PackageManager.PERMISSION_GRANTED
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(CircleShape)
                                    .background(
                                        if (granted) colors.success.copy(alpha = 0.14f)
                                        else colors.surfaceRaised.copy(alpha = 0.72f)
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (granted) colors.success.copy(alpha = 0.45f)
                                        else colors.surfaceBorder,
                                        shape = CircleShape
                                    )
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.Security,
                                    contentDescription = if (granted) "Granted" else "Required",
                                    tint = if (granted) colors.success else colors.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = if (granted) "ON" else "OFF",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (granted) colors.success else colors.textTertiary
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        NovaButton(
                            text = "Grant Permissions",
                            onClick = { permLauncher.launch(requiredPerms.toTypedArray()) },
                            style = NovaButtonStyle.SECONDARY,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "onboarding_grant_permissions_button"
                        )
                    }
                }
            }
        }

        // Indicator dots
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = NovaSpacing.lg),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(pages.size) { i ->
                val active = pagerState.currentPage == i
                Box(
                    modifier = Modifier
                        .height(8.dp)
                        .width(if (active) 24.dp else 8.dp)
                        .clip(CircleShape)
                        .background(if (active) colors.accent else colors.textTertiary.copy(alpha = 0.35f))
                )
                if (i < pages.lastIndex) Spacer(Modifier.width(NovaSpacing.sm))
            }
        }

        val isLast = pagerState.currentPage == pages.lastIndex
        NovaButton(
            text = if (isLast) "Start with $assistantName" else "Continue",
            onClick = {
                if (isLast) onFinish()
                else scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
            },
            style = NovaButtonStyle.PRIMARY,
            modifier = Modifier.fillMaxWidth(),
            testTag = "onboarding_primary_button"
        )
        Spacer(Modifier.height(NovaSpacing.md))
    }
}
