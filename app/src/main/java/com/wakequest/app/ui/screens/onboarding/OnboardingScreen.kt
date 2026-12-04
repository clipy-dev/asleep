package com.wakequest.app.ui.screens.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wakequest.app.R

/**
 * Three-page onboarding (feature #9). Fires only once per install (SettingsRepository.onboarded).
 * Skip jumps straight to the app; "Get started" marks onboarding complete.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun OnboardingScreen(onComplete: () -> Unit) {
    var page by rememberSaveable { mutableStateOf<Int>(0) }
    val pages = listOf(
        OnboardingPage(
            emoji = "⏰",
            title = R.string.onboarding_welcome_title,
            body = R.string.onboarding_welcome_body,
            accent = MaterialTheme.colorScheme.primary
        ),
        OnboardingPage(
            emoji = "🔥",
            title = R.string.onboarding_streak_title,
            body = R.string.onboarding_streak_body,
            accent = MaterialTheme.colorScheme.tertiary
        ),
        OnboardingPage(
            emoji = "🔐",
            title = R.string.onboarding_permissions_title,
            body = R.string.onboarding_permissions_body,
            accent = MaterialTheme.colorScheme.secondary
        )
    )

    Scaffold { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onComplete) {
                    Text(stringResource(R.string.onboarding_skip))
                }
            }

            Spacer(Modifier.height(32.dp))

            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    (slideInHorizontally { w -> w } + fadeIn()) togetherWith
                        (slideOutHorizontally { w -> -w } + fadeOut())
                },
                label = "onboarding-page",
                modifier = Modifier.weight(1f)
            ) { current ->
                val p = pages[current]
                Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        Modifier
                            .size(120.dp)
                            .clip(CircleShape)
                            .background(p.accent.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(p.emoji, fontSize = 64.sp)
                    }
                    Spacer(Modifier.height(32.dp))
                    Text(
                        stringResource(p.title),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        stringResource(p.body),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Page dots
            Row(
                Modifier.padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pages.indices.forEach { i ->
                    Box(
                        Modifier
                            .size(if (i == page) 10.dp else 8.dp)
                            .clip(CircleShape)
                            .background(
                                if (i == page) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                    )
                }
            }

            Button(
                onClick = {
                    if (page < pages.lastIndex) page++ else onComplete()
                },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    stringResource(
                        if (page < pages.lastIndex) R.string.onboarding_next else R.string.onboarding_start
                    ),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

private data class OnboardingPage(
    val emoji: String,
    val title: Int,
    val body: Int,
    val accent: androidx.compose.ui.graphics.Color
)
