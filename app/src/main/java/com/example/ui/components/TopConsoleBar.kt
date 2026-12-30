package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AutomationState
import com.example.ui.theme.CpaBg
import com.example.ui.theme.CpaBorder
import com.example.ui.theme.CpaCard
import com.example.ui.theme.CpaError
import com.example.ui.theme.CpaPrimary
import com.example.ui.theme.CpaSuccess
import com.example.ui.theme.CpaText
import com.example.ui.theme.CpaTextMuted
import com.example.ui.theme.CpaWarning

@Composable
fun TopConsoleBar(
    automationState: AutomationState,
    disableWebRtc: Boolean = false,
    onToggleAutomation: () -> Unit,
    onRefreshGeo: () -> Unit,
    onToggleDisableWebRtc: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val targetButtonColor = if (automationState.isRunning) {
        when (automationState.intelRiskLevel) {
            "critical" -> CpaError
            "high" -> Color(0xFFE65100)
            "medium" -> CpaWarning
            else -> CpaError
        }
    } else {
        CpaPrimary
    }
    val buttonColor by animateColorAsState(
        targetValue = targetButtonColor,
        animationSpec = tween(durationMillis = 180),
        label = "start_stop_color"
    )
    val buttonContentColor = if (automationState.isRunning) {
        if (automationState.intelRiskLevel == "medium") Color.Black else Color.White
    } else {
        Color.Black
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(CpaCard)
            .border(1.dp, CpaBorder)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Title and IP + WebRTC badges
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (automationState.isRunning) CpaSuccess else CpaPrimary)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "SMART AUTOMATOR",
                        color = CpaText,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "R:${automationState.completedThisSession} • L:${automationState.leadsThisSession}",
                        color = CpaTextMuted,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1
                    )
                }

                // IP indicator + WebRTC quick badge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(4.dp))
                            .background(CpaBg)
                            .clickable { onRefreshGeo() }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "IP: ${automationState.activeIp}",
                            color = CpaTextMuted,
                            fontSize = 9.5.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh IP",
                            tint = CpaPrimary,
                            modifier = Modifier.size(11.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (disableWebRtc) CpaError.copy(alpha = 0.2f) else CpaBg)
                            .border(
                                0.5.dp,
                                if (disableWebRtc) CpaError else CpaPrimary.copy(alpha = 0.5f),
                                RoundedCornerShape(4.dp)
                            )
                            .clickable { onToggleDisableWebRtc?.invoke(!disableWebRtc) }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (disableWebRtc) "WebRTC OFF" else "WebRTC SPOOF",
                            color = if (disableWebRtc) CpaError else CpaSuccess,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1
                        )
                    }
                }
            }

            // Right: Start / Stop Button
            Button(
                onClick = onToggleAutomation,
                colors = ButtonDefaults.buttonColors(
                    containerColor = buttonColor,
                    contentColor = buttonContentColor
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("toggle_automation_button")
            ) {
                Icon(
                    imageVector = if (automationState.isRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = if (automationState.isRunning) "Stop" else "Start",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (automationState.isRunning) "STOP" else "START",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1
                    )
                    if (automationState.isRunning && automationState.intelRiskLevel != "low") {
                        Text(
                            text = when (automationState.intelRiskLevel) {
                                "critical" -> "خطر حرج"
                                "high" -> "خطر مرتفع"
                                else -> "انتباه"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.5.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
