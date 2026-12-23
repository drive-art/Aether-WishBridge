package com.aether.app.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.drawPath
import androidx.compose.ui.graphics.drawscope.drawRect
import androidx.compose.ui.unit.dp
import com.aether.app.data.LiveCharacterType
import com.aether.app.ui.theme.MaterialTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LiveCharacterIcon(
    type: LiveCharacterType,
    intensity: Int,
    characterName: String = "Аля",
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    isActive: Boolean = false
) {
    val infiniteTransition = rememberInfiniteTransition(label = "")
    val floatIntensity = (intensity / 100f).coerceIn(0f, 1f)

    // Tail animation speed based on CPU load simulation (using intensity)
    val tailSpeed = 0.5f + floatIntensity * 2f

    // Different animations for each character type
    when (type) {
        LiveCharacterType.FOX -> FoxCharacter(
            modifier = modifier,
            tint = tint,
            intensity = floatIntensity,
            tailSpeed = tailSpeed,
            isActive = isActive,
            infiniteTransition = infiniteTransition,
            characterName = characterName
        )
        LiveCharacterType.OWL -> OwlCharacter(
            modifier = modifier,
            tint = tint,
            intensity = floatIntensity,
            isActive = isActive,
            infiniteTransition = infiniteTransition,
            characterName = characterName
        )
        LiveCharacterType.ROBOT -> RobotCharacter(
            modifier = modifier,
            tint = tint,
            intensity = floatIntensity,
            isActive = isActive,
            infiniteTransition = infiniteTransition,
            characterName = characterName
        )
        LiveCharacterType.LETTER_A -> AetherMark(size = 22.dp, modifier)
    }
}

@Composable
private fun FoxCharacter(
    modifier: Modifier,
    tint: Color,
    intensity: Float,
    tailSpeed: Float,
    isActive: Boolean,
    infiniteTransition: androidx.compose.animation.core.InfiniteTransition,
    characterName: String
) {
    val tailAngle = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = (2000 / tailSpeed).roundToInt(), easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "foxTail"
    )

    val earTwitch = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 3000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "foxEar"
    )

    val bodySway = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 4000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "foxSway"
    )

    val sleepPhase = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "foxSleep"
    )

    val eyeBlink = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 4000, delayMillis = 2000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "foxBlink"
    )

    Canvas(modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val scale = 0.7f * intensity + 0.3f // Minimal size when intensity is 0

        // Tail - animated
        val tailBaseX = cx + w * 0.3f
        val tailBaseY = cy + h * 0.1f
        val tailLength = w * 0.35f * scale
        val tailAngleRad = (tailAngle.value * 0.5f - 0.25f) * PI * intensity

        val tailPath = Path().apply {
            moveTo(tailBaseX, tailBaseY)
            cubicTo(
                tailBaseX + cos(tailAngleRad) * tailLength * 0.5f,
                tailBaseY + sin(tailAngleRad) * tailLength * 0.5f,
                tailBaseX + cos(tailAngleRad) * tailLength,
                tailBaseY + sin(tailAngleRad) * tailLength,
                tailBaseX + cos(tailAngleRad) * tailLength * 1.2f,
                tailBaseY + sin(tailAngleRad) * tailLength * 1.2f
            )
        }
        drawPath(tailPath, tint, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx() * scale, cap = androidx.compose.ui.graphics.drawscope.StrokeCap.Round))

        // Body
        val bodyRadius = w * 0.18f * scale
        val bodyX = cx + bodySway.value * w * 0.02f
        val bodyY = cy + h * 0.05f
        drawRect(tint, topLeft = androidx.compose.ui.geometry.Offset(bodyX - bodyRadius, bodyY - bodyRadius * 0.8f), size = androidx.compose.ui.geometry.Size(bodyRadius * 2f, bodyRadius * 1.6f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(bodyRadius * 0.5f))

        // Head
        val headRadius = w * 0.15f * scale
        val headX = bodyX - bodyRadius * 0.9f
        val headY = bodyY - bodyRadius * 0.6f
        drawRect(tint, topLeft = androidx.compose.ui.geometry.Offset(headX - headRadius, headY - headRadius), size = androidx.compose.ui.geometry.Size(headRadius * 2f, headRadius * 2f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(headRadius * 0.6f))

        // Ears - animated twitch
        val earHeight = headRadius * 0.8f
        val earTwitchAmount = earTwitch.value * 0.1f * intensity
        // Left ear
        val leftEarPath = Path().apply {
            moveTo(headX - headRadius * 0.6f + earTwitchAmount, headY - headRadius)
            lineTo(headX - headRadius * 0.3f + earTwitchAmount, headY - headRadius - earHeight)
            lineTo(headX - headRadius * 0.0f + earTwitchAmount, headY - headRadius)
            close()
        }
        drawPath(leftEarPath, tint)

        // Right ear
        val rightEarPath = Path().apply {
            moveTo(headX + headRadius * 0.0f - earTwitchAmount, headY - headRadius)
            lineTo(headX + headRadius * 0.3f - earTwitchAmount, headY - headRadius - earHeight)
            lineTo(headX + headRadius * 0.6f - earTwitchAmount, headY - headRadius)
            close()
        }
        drawPath(rightEarPath, tint)

        // Eyes - blink animation
        val eyeY = headY - headRadius * 0.15f
        val eyeOffset = headRadius * 0.35f
        val isBlinking = (eyeBlink.value % 1f) < 0.1f
        val eyeHeight = if (isBlinking) 1.dp.toPx() else headRadius * 0.25f

        // Left eye
        drawRect(tint.copy(alpha = 0.9f), topLeft = androidx.compose.ui.geometry.Offset(headX - eyeOffset - headRadius * 0.1f, eyeY - eyeHeight / 2), size = androidx.compose.ui.geometry.Size(headRadius * 0.2f, eyeHeight), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()))

        // Right eye
        drawRect(tint.copy(alpha = 0.9f), topLeft = androidx.compose.ui.geometry.Offset(headX + eyeOffset - headRadius * 0.1f, eyeY - eyeHeight / 2), size = androidx.compose.ui.geometry.Size(headRadius * 0.2f, eyeHeight), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()))

        // Nose
        drawRect(tint, topLeft = androidx.compose.ui.geometry.Offset(headX - headRadius * 0.05f, headY + headRadius * 0.2f), size = androidx.compose.ui.geometry.Size(headRadius * 0.1f, headRadius * 0.1f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()))

        // State indicators - sleeping, working, etc.
        if (!isActive && sleepPhase.value < 0.3f) {
            // Sleeping - Zzz
            val zzzAlpha = (1f - (sleepPhase.value / 0.3f)) * intensity
            drawRect(tint.copy(alpha = zzzAlpha), topLeft = androidx.compose.ui.geometry.Offset(headX + headRadius * 0.8f, headY - headRadius * 1.2f), size = androidx.compose.ui.geometry.Size(w * 0.15f, h * 0.1f))
        }
    }
}

@Composable
private fun OwlCharacter(
    modifier: Modifier,
    tint: Color,
    intensity: Float,
    isActive: Boolean,
    infiniteTransition: androidx.compose.animation.core.InfiniteTransition,
    characterName: String
) {
    val headTurn = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 5000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "owlTurn"
    )

    val eyeBlink = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 5000, delayMillis = 2000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "owlBlink"
    )

    val featherRuffle = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 3000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "owlRuffle"
    )

    Canvas(modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val scale = 0.7f * intensity + 0.3f

        // Body
        val bodyRadius = w * 0.18f * scale
        drawRect(tint, topLeft = androidx.compose.ui.geometry.Offset(cx - bodyRadius, cy - bodyRadius * 0.5f), size = androidx.compose.ui.geometry.Size(bodyRadius * 2f, bodyRadius * 1.5f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(bodyRadius * 0.4f))

        // Head - turns
        val headRadius = w * 0.14f * scale
        val headTurnAmount = headTurn.value * 0.15f * intensity
        val headX = cx + headTurnAmount
        val headY = cy - bodyRadius * 0.8f
        drawRect(tint, topLeft = androidx.compose.ui.geometry.Offset(headX - headRadius, headY - headRadius), size = androidx.compose.ui.geometry.Size(headRadius * 2f, headRadius * 2f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(headRadius * 0.5f))

        // Eyes - big owl eyes with blink
        val eyeY = headY - headRadius * 0.1f
        val eyeOffset = headRadius * 0.4f
        val isBlinking = (eyeBlink.value % 1f) < 0.1f
        val eyeHeight = if (isBlinking) 1.dp.toPx() else headRadius * 0.3f
        val eyeWidth = headRadius * 0.3f

        // Left eye
        drawRect(tint.copy(alpha = 0.95f), topLeft = androidx.compose.ui.geometry.Offset(headX - eyeOffset - eyeWidth / 2, eyeY - eyeHeight / 2), size = androidx.compose.ui.geometry.Size(eyeWidth, eyeHeight), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
        // Right eye
        drawRect(tint.copy(alpha = 0.95f), topLeft = androidx.compose.ui.geometry.Offset(headX + eyeOffset - eyeWidth / 2, eyeY - eyeHeight / 2), size = androidx.compose.ui.geometry.Size(eyeWidth, eyeHeight), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))

        // Pupils - follow head turn
        val pupilOffset = headTurnAmount * 0.5f
        val pupilSize = eyeWidth * 0.4f
        drawRect(Color.Black, topLeft = androidx.compose.ui.geometry.Offset(headX - eyeOffset + pupilOffset - pupilSize / 2, eyeY - pupilSize / 2), size = androidx.compose.ui.geometry.Size(pupilSize, pupilSize), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()))
        drawRect(Color.Black, topLeft = androidx.compose.ui.geometry.Offset(headX + eyeOffset + pupilOffset - pupilSize / 2, eyeY - pupilSize / 2), size = androidx.compose.ui.geometry.Size(pupilSize, pupilSize), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()))

        // Beak
        val beakPath = Path().apply {
            moveTo(headX, headY + headRadius * 0.1f)
            lineTo(headX - headRadius * 0.15f, headY + headRadius * 0.3f)
            lineTo(headX + headRadius * 0.15f, headY + headRadius * 0.3f)
            close()
        }
        drawPath(beakPath, tint.copy(alpha = 0.8f))

        // Feather ruffle
        if (featherRuffle.value > 0.5f && intensity > 0.3f) {
            val ruffleAlpha = (featherRuffle.value - 0.5f) * 2f * intensity
            for (i in 0..3) {
                val angle = (i * PI / 2) + featherRuffle.value * 0.2f
                val ruffleX = cx + cos(angle) * bodyRadius * 0.9f
                val ruffleY = cy + sin(angle) * bodyRadius * 0.7f
                drawRect(tint.copy(alpha = ruffleAlpha), topLeft = androidx.compose.ui.geometry.Offset(ruffleX - 2.dp.toPx(), ruffleY - 2.dp.toPx()), size = androidx.compose.ui.geometry.Size(4.dp.toPx(), 4.dp.toPx()))
            }
        }
    }
}

@Composable
private fun RobotCharacter(
    modifier: Modifier,
    tint: Color,
    intensity: Float,
    isActive: Boolean,
    infiniteTransition: androidx.compose.animation.core.InfiniteTransition,
    characterName: String
) {
    val panelGlow = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "robotGlow"
    )

    val antennaBlink = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 2000, delayMillis = 1000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "robotAntenna"
    )

    val armMove = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 2500, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "robotArm"
    )

    Canvas(modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val scale = 0.7f * intensity + 0.3f

        // Body - rectangular
        val bodyWidth = w * 0.35f * scale
        val bodyHeight = h * 0.3f * scale
        val bodyRect = androidx.compose.ui.geometry.Rect(
            left = cx - bodyWidth / 2,
            top = cy - bodyHeight / 2 + h * 0.05f,
            right = cx + bodyWidth / 2,
            bottom = cy + bodyHeight / 2 + h * 0.05f
        )
        drawRect(tint, bodyRect, cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx() * scale))

        // Panel glow
        val panelAlpha = 0.3f + panelGlow.value * 0.4f * intensity
        drawRect(tint.copy(alpha = panelAlpha), androidx.compose.ui.geometry.Rect(
            left = cx - bodyWidth / 2 + 4.dp.toPx(),
            top = cy - bodyHeight / 2 + h * 0.05f + 4.dp.toPx(),
            right = cx + bodyWidth / 2 - 4.dp.toPx(),
            bottom = cy - bodyHeight / 2 + h * 0.05f + 8.dp.toPx()
        ), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))

        // Head
        val headWidth = w * 0.25f * scale
        val headHeight = h * 0.18f * scale
        val headRect = androidx.compose.ui.geometry.Rect(
            left = cx - headWidth / 2,
            top = cy - bodyHeight / 2 - headHeight + h * 0.05f,
            right = cx + headWidth / 2,
            bottom = cy - bodyHeight / 2 + h * 0.05f
        )
        drawRect(tint, headRect, cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx() * scale))

        // Eyes - LED style
        val eyeY = headRect.top + headHeight * 0.4f
        val eyeOffset = headWidth * 0.25f
        val eyeSize = headWidth * 0.12f
        val eyeColor = if ((antennaBlink.value % 1f) < 0.1f) tint.copy(alpha = 0.3f) else tint

        drawRect(eyeColor, androidx.compose.ui.geometry.Rect(
            left = cx - eyeOffset - eyeSize / 2,
            top = eyeY - eyeSize / 2,
            right = cx - eyeOffset + eyeSize / 2,
            bottom = eyeY + eyeSize / 2
        ), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()))

        drawRect(eyeColor, androidx.compose.ui.geometry.Rect(
            left = cx + eyeOffset - eyeSize / 2,
            top = eyeY - eyeSize / 2,
            right = cx + eyeOffset + eyeSize / 2,
            bottom = eyeY + eyeSize / 2
        ), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()))

        // Antenna
        val antennaX = cx
        val antennaY = headRect.top - h * 0.1f
        val antennaTopY = antennaY - (antennaBlink.value * 0.5f + 0.5f) * h * 0.1f * intensity
        drawRect(tint, androidx.compose.ui.geometry.Rect(
            left = antennaX - 1.dp.toPx(),
            top = antennaTopY,
            right = antennaX + 1.dp.toPx(),
            bottom = antennaY
        ))

        // Antenna ball
        val ballColor = if ((antennaBlink.value % 1f) < 0.1f) tint.copy(alpha = 0.3f) else tint
        drawRect(ballColor, androidx.compose.ui.geometry.Rect(
            left = antennaX - 3.dp.toPx(),
            top = antennaTopY - 3.dp.toPx(),
            right = antennaX + 3.dp.toPx(),
            bottom = antennaTopY + 3.dp.toPx()
        ), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))

        // Arms - moving
        val armLength = bodyWidth * 0.4f
        val armAngle = armMove.value * 0.3f * intensity
        // Left arm
        val leftArmPath = Path().apply {
            moveTo(bodyRect.left, cy + h * 0.05f)
            lineTo(bodyRect.left - cos(armAngle) * armLength, cy + sin(armAngle) * armLength)
        }
        drawPath(leftArmPath, tint, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx() * scale, cap = androidx.compose.ui.graphics.drawscope.StrokeCap.Round))

        // Right arm
        val rightArmPath = Path().apply {
            moveTo(bodyRect.right, cy + h * 0.05f)
            lineTo(bodyRect.right + cos(armAngle) * armLength, cy + sin(armAngle) * armLength)
        }
        drawPath(rightArmPath, tint, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx() * scale, cap = androidx.compose.ui.graphics.drawscope.StrokeCap.Round))

        // Legs
        val legHeight = h * 0.12f * scale
        drawRect(tint, androidx.compose.ui.geometry.Rect(
            left = cx - bodyWidth * 0.3f,
            top = bodyRect.bottom,
            right = cx - bodyWidth * 0.3f + 4.dp.toPx(),
            bottom = bodyRect.bottom + legHeight
        ), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()))
        drawRect(tint, androidx.compose.ui.geometry.Rect(
            left = cx + bodyWidth * 0.3f - 4.dp.toPx(),
            top = bodyRect.bottom,
            right = cx + bodyWidth * 0.3f,
            bottom = bodyRect.bottom + legHeight
        ), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()))
    }
}
