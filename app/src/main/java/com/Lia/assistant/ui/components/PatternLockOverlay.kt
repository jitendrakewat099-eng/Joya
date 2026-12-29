package com.Lia.assistant.ui.components

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.Lia.assistant.core.JoyaPatternLockStore
import kotlinx.coroutines.delay

/**
 * Full-screen 3D luminous Pattern Lock gate protecting Joya when enabled.
 * Supports both drawing the 3x3 pattern and speaking the user's voice unlock phrase.
 */
@Composable
fun PatternLockGateOverlay(
    assistantName: String
) {
    val context = LocalContext.current
    var padStatus by remember { mutableStateOf(PatternPadStatus.IDLE) }
    var message by remember { mutableStateOf("बॉस, खोलने के लिए अपना पैटर्न बनाओ") }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty()
            val unlocked = matches.any { JoyaPatternLockStore.unlockWithVoice(context, it) }
            if (unlocked) {
                padStatus = PatternPadStatus.SUCCESS
                message = "खुल गया बॉस!"
            } else {
                padStatus = PatternPadStatus.ERROR
                message = "बोलकर अनलॉक मैच नहीं हुआ — पैटर्न बनाओ या फिर बोलो।"
            }
        }
    }

    LaunchedEffect(padStatus) {
        if (padStatus == PatternPadStatus.ERROR) {
            delay(1_100L)
            padStatus = PatternPadStatus.IDLE
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0A1226), Color(0xFF122347), Color(0xFF0D1730))
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 380.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(listOf(Color(0xFF38BDF8), Color(0xFF1E3A8A)))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "$assistantName locked",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }

            Text(
                text = "$assistantName लॉक है",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = Color.White
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = when (padStatus) {
                    PatternPadStatus.ERROR -> Color(0xFFFF8A8A)
                    PatternPadStatus.SUCCESS -> Color(0xFF6EE7B7)
                    else -> Color(0xFFCBD5E1)
                },
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(6.dp))

            Joya3DPatternPad(
                status = padStatus,
                onPatternComplete = { nodes ->
                    if (JoyaPatternLockStore.verifyPattern(context, nodes)) {
                        padStatus = PatternPadStatus.SUCCESS
                        message = "खुल गया बॉस!"
                    } else {
                        padStatus = PatternPadStatus.ERROR
                        message = "गलत पैटर्न — फिर से कोशिश करो बॉस"
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            )

            NovaButton(
                text = "बोलकर खोलो (Voice Unlock)",
                icon = Icons.Default.Mic,
                style = NovaButtonStyle.PRIMARY,
                onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "बोलो: \"${JoyaPatternLockStore.getVoicePhrase(context)}\"")
                    }
                    runCatching { voiceLauncher.launch(intent) }
                        .onFailure { message = "Voice mic उपलब्ध नहीं है — पैटर्न से खोलो।" }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pattern_lock_voice_unlock_btn")
            )

            Text(
                text = "नोट: Android की सुरक्षा के कारण यह पैटर्न लॉक Joya के अंदर काम करता है। फ़ोन का सिस्टम लॉक सेटिंग्स से बदलता है।",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF94A3B8),
                textAlign = TextAlign.Center
            )
        }
    }
}
