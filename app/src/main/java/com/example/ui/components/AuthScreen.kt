package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CyanBright
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StatusRose
import com.example.ui.theme.TextPrimary

/**
 * Ultra-minimal, clutter-free Nexus AI Login Screen with strictly 3 core elements:
 * 1. Large glossy 3D holographic glowing AI orb logo (with 5-tap secret Admin trigger)
 * 2. Bold uppercase gradient/glow headline: "WELCOME TO NEXUS AI"
 * 3. Tactile 3D glassmorphic pill buttons: "Sign in with Google" and "Continue as Guest"
 */
@Composable
fun AuthWelcomeScreen(
    isFirebaseConfigured: Boolean,
    isSigningIn: Boolean,
    errorMessage: String?,
    onLogoTapped: () -> Unit,
    onGoogleSignInClick: () -> Unit,
    onContinueAsGuestClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("auth_welcome_screen")
    ) {
        val viewportHeight = maxHeight

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = viewportHeight)
                .padding(horizontal = 28.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 400.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Element 1: Large Glossy 3D Holographic AI Orb (5-tap secret Admin trigger)
                HolographicOrbLogo(
                    onTap = onLogoTapped,
                    orbDiameter = 176.dp,
                    modifier = Modifier.testTag("auth_logo_emblem")
                )

                Spacer(Modifier.height(22.dp))

                // Element 2: Bold Uppercase Gradient/Glow Headline
                Text(
                    text = stringResource(R.string.auth_welcome_title),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.6.sp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White,
                                CyanBright,
                                ElectricBlueBright
                            )
                        ),
                        shadow = Shadow(
                            color = ElectricBlue.copy(alpha = 0.55f),
                            offset = Offset(0f, 0f),
                            blurRadius = 22f
                        )
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("auth_welcome_headline")
                )

                Spacer(Modifier.height(44.dp))

                // Inline 3D Beveled Error Banner (only visible if a sign-in attempt fails)
                if (!errorMessage.isNullOrBlank()) {
                    Glass3DSurface(
                        shape = RoundedCornerShape(16.dp),
                        cornerRadius = 16.dp,
                        backgroundBrush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF3A141E).copy(alpha = 0.94f),
                                Color(0xFF230D14).copy(alpha = 0.96f),
                                Color(0xFF16090D)
                            )
                        ),
                        borderBrush = Brush.verticalGradient(
                            colors = listOf(
                                StatusRose.copy(alpha = 0.72f),
                                StatusRose.copy(alpha = 0.30f),
                                Color(0xFF260A11)
                            )
                        ),
                        shadowElevation = 10.dp,
                        shadowColor = StatusRose,
                        topSheenAlpha = 0.14f,
                        innerShadowAlpha = 0.34f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 18.dp)
                            .testTag("auth_error_banner")
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusRose,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                        )
                    }
                }

                // Element 3: 3D Tactile Glassmorphic Pill Buttons ("Sign in with Google" + "Continue as Guest")
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Tactile3DPillButton(
                        onClick = onGoogleSignInClick,
                        enabled = !isSigningIn && isFirebaseConfigured,
                        style = Glass3DButtonStyle.PearlGlass,
                        cornerRadius = 28.dp,
                        minHeight = 56.dp,
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("google_sign_in_button")
                    ) {
                        if (isSigningIn) {
                            CircularProgressIndicator(
                                color = ElectricBlue,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.auth_signing_in),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFF0F172A),
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .shadow(4.dp, CircleShape, ambientColor = ElectricBlue, spotColor = ElectricBlue)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(listOf(ElectricBlue, ElectricCyan))
                                    )
                                    .border(
                                        width = 0.8.dp,
                                        color = Color.White.copy(alpha = 0.65f),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "G",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.auth_sign_in_google),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFF0F172A),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Tactile3DPillButton(
                        onClick = onContinueAsGuestClick,
                        enabled = !isSigningIn,
                        style = Glass3DButtonStyle.ObsidianGlass,
                        cornerRadius = 28.dp,
                        minHeight = 56.dp,
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("continue_as_guest_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PersonOutline,
                            contentDescription = null,
                            tint = CyanBright,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.auth_continue_guest),
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
