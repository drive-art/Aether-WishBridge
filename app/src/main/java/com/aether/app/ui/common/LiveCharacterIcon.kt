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
import com.aether.app.data.CharacterState
import com.aether.app.data.LiveCharacterType
import com.aether.app.data.SystemMonitor
import com.aether.app.ui.theme.MaterialTheme
import kotlinx.coroutines.flow.collectAsStateWithLifecycle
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
    isActive: Boolean = false,
    systemMonitor: SystemMonitor? = null,
    isTaskRunning: Boolean = false,
    lastTaskResult: com.aether.app.data.TaskResult? = null
) {
    val infiniteTransition = rememberInfiniteTransition(label = "")
    val floatIntensity = (intensity / 100f).coerceIn(0f, 1f)

    // Tail animation speed based on CPU load simulation (using intensity)
    val tailSpeed = 0.5f + floatIntensity * 2f

    // Collect system metrics
    val cpuUsage by systemMonitor?.cpuUsage?.collectAsStateWithLifecycle(initialValue = 0f) ?: 0f
    val temperature by systemMonitor?.temperature?.collectAsStateWithLifecycle(initialValue = 25) ?: 25
    val thermalStatus by systemMonitor?.thermalStatus?.collectAsStateWithLifecycle(initialValue = com.aether.app.data.ThermalStatus.NORMAL) ?: com.aether.app.data.ThermalStatus.NORMAL
    val isAppActive = isActive // When tab is selected/active

    // Derive character state from system metrics
    val characterState = com.aether.app.data.deriveCharacterState(
        cpuUsage = cpuUsage,
        temperature = temperature,
        thermalStatus = thermalStatus,
        isAppActive = isAppActive,
        isTaskRunning = isTaskRunning,
        lastTaskResult = lastTaskResult
    )

    // Different animations for each character type
    when (type) {
        LiveCharacterType.FOX -> FoxCharacter(
            modifier = modifier,
            tint = tint,
            intensity = floatIntensity,
            tailSpeed = tailSpeed,
            isActive = isActive,
            infiniteTransition = infiniteTransition,
            characterName = characterName,
            characterState = characterState
        )
        LiveCharacterType.OWL -> OwlCharacter(
            modifier = modifier,
            tint = tint,
            intensity = floatIntensity,
            isActive = isActive,
            infiniteTransition = infiniteTransition,
            characterName = characterName,
            characterState = characterState
        )
        LiveCharacterType.ROBOT -> RobotCharacter(
            modifier = modifier,
            tint = tint,
            intensity = floatIntensity,
            isActive = isActive,
            infiniteTransition = infiniteTransition,
            characterName = characterName,
            characterState = characterState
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
    characterName: String,
    characterState: CharacterState = CharacterState.IDLE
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

    // State-specific animations
    val thinkingPulse = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 800, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "foxThink"
    )

    val workingGear = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "foxWork"
    )

    val happyWag = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 600, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "foxHappy"
    )

    val errorShake = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 100, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "foxError"
    )

    Canvas(modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val scale = 0.7f * intensity + 0.3f // Minimal size when intensity is 0

        // Tail - animated based on state
        val tailBaseX = cx + w * 0.3f
        val tailBaseY = cy + h * 0.1f
        val tailLength = w * 0.35f * scale
        
        // Tail speed and pattern based on character state
        val (tailSpeedMult, tailPattern) = when (characterState) {
            CharacterState.SLEEPING -> 0.1f to 0f  // Very slow, minimal
            CharacterState.IDLE -> 0.5f to 0f      // Slow, gentle
            CharacterState.THINKING -> 1.5f to 1f   // Fast, erratic
            CharacterState.WORKING -> 1.2f to 1f    // Medium, rhythmic
            CharacterState.WARMING -> 0.8f to 0f    // Slow, drooping
            CharacterState.TIRED -> 0.3f to 0f      // Very slow, limp
            CharacterState.HAPPY -> 2.0f to 1f      // Very fast, excited
            CharacterState.ERROR -> 3.0f to 1f      // Frantic
        }
        
        val tailAngleRad = (tailAngle.value * 0.5f - 0.25f) * PI * intensity * tailSpeedMult
        val tailWagOffset = when (characterState) {
            CharacterState.HAPPY -> happyWag.value * 0.3f * PI * intensity
            CharacterState.ERROR -> errorShake.value * 0.2f * PI * intensity
            else -> 0f
        }

        val tailPath = Path().apply {
            moveTo(tailBaseX, tailBaseY)
            cubicTo(
                tailBaseX + cos(tailAngleRad + tailWagOffset) * tailLength * 0.5f,
                tailBaseY + sin(tailAngleRad + tailWagOffset) * tailLength * 0.5f,
                tailBaseX + cos(tailAngleRad + tailWagOffset) * tailLength,
                tailBaseY + sin(tailAngleRad + tailWagOffset) * tailLength,
                tailBaseX + cos(tailAngleRad + tailWagOffset) * tailLength * 1.2f,
                tailBaseY + sin(tailAngleRad + tailWagOffset) * tailLength * 1.2f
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

        // Ears - animated twitch (state-aware)
        val earHeight = headRadius * 0.8f
        val earTwitchAmount = when (characterState) {
            CharacterState.SLEEPING -> 0f
            CharacterState.THINKING -> earTwitch.value * 0.15f * intensity
            CharacterState.ERROR -> errorShake.value * 0.1f * intensity
            else -> earTwitch.value * 0.1f * intensity
        }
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

        // Eyes - state-aware
        val eyeY = headY - headRadius * 0.15f
        val eyeOffset = headRadius * 0.35f
        val (isBlinking, eyeHeight, eyeShape) = when (characterState) {
            CharacterState.SLEEPING -> (true, 1.dp.toPx(), "closed")
            CharacterState.THINKING -> ((eyeBlink.value % 1f) < 0.05f, headRadius * 0.15f, "narrow")  // Squinting
            CharacterState.WORKING -> ((eyeBlink.value % 1f) < 0.1f, headRadius * 0.25f, "normal")
            CharacterState.HAPPY -> ((eyeBlink.value % 1f) < 0.1f, headRadius * 0.3f, "bright")   // Bigger eyes
            CharacterState.ERROR -> ((eyeBlink.value % 1f) < 0.05f, headRadius * 0.15f, "wide")    // Wide, alert
            CharacterState.TIRED -> ((eyeBlink.value % 1f) < 0.2f, headRadius * 0.1f, "half")     // Half-closed
            CharacterState.WARMING -> ((eyeBlink.value % 1f) < 0.1f, headRadius * 0.2f, "droopy")
            else -> ((eyeBlink.value % 1f) < 0.1f, headRadius * 0.25f, "normal")
        }

        // Left eye
        drawRect(tint.copy(alpha = 0.9f), topLeft = androidx.compose.ui.geometry.Offset(headX - eyeOffset - headRadius * 0.1f, eyeY - eyeHeight / 2), size = androidx.compose.ui.geometry.Size(headRadius * 0.2f, eyeHeight), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()))

        // Right eye
        drawRect(tint.copy(alpha = 0.9f), topLeft = androidx.compose.ui.geometry.Offset(headX + eyeOffset - headRadius * 0.1f, eyeY - eyeHeight / 2), size = androidx.compose.ui.geometry.Size(headRadius * 0.2f, eyeHeight), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()))

        // Nose
        drawRect(tint, topLeft = androidx.compose.ui.geometry.Offset(headX - headRadius * 0.05f, headY + headRadius * 0.2f), size = androidx.compose.ui.geometry.Size(headRadius * 0.1f, headRadius * 0.1f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()))

        // State-specific visual indicators
        when (characterState) {
            CharacterState.SLEEPING -> {
                // Zzz bubbles
                if (sleepPhase.value < 0.3f) {
                    val zzzAlpha = (1f - (sleepPhase.value / 0.3f)) * intensity
                    drawRect(tint.copy(alpha = zzzAlpha), topLeft = androidx.compose.ui.geometry.Offset(headX + headRadius * 0.8f, headY - headRadius * 1.2f), size = androidx.compose.ui.geometry.Size(w * 0.15f, h * 0.1f))
                }
            }
            CharacterState.THINKING -> {
                // Thought bubble with pulsing dots
                val pulseAlpha = 0.5f + thinkingPulse.value * 0.5f
                for (i in 0..2) {
                    val dotAlpha = pulseAlpha * (1f - abs(i - 1) * 0.3f)
                    drawRect(tint.copy(alpha = dotAlpha * intensity), topLeft = androidx.compose.ui.geometry.Offset(headX + headRadius * 0.8f + i * 4.dp.toPx(), headY - headRadius * 1.2f), size = androidx.compose.ui.geometry.Size(3.dp.toPx(), 3.dp.toPx()))
                }
            }
            CharacterState.WORKING -> {
                // Gear/cog animation
                val gearAngle = workingGear.value * 2f * PI
                val gearRadius = headRadius * 0.4f
                val gearPath = Path().apply {
                    for (i in 0..7) {
                        val angle = gearAngle + i * PI / 4
                        val innerR = gearRadius * 0.6f
                        val outerR = gearRadius
                        moveTo(headX + headRadius * 1.3f + cos(angle) * innerR, headY - headRadius * 0.5f + sin(angle) * innerR)
                        lineTo(headX + headRadius * 1.3f + cos(angle) * outerR, headY - headRadius * 0.5f + sin(angle) * outerR)
                    }
                }
                drawPath(gearPath, tint, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx() * scale))
            }
            CharacterState.HAPPY -> {
                // Sparkles
                val sparkleAlpha = 0.7f + happyWag.value * 0.3f
                for (i in 0..3) {
                    val angle = i * PI / 2 + happyWag.value * PI
                    val r = headRadius * 1.2f
                    val sx = headX + cos(angle) * r
                    val sy = headY - headRadius * 0.5f + sin(angle) * r
                    drawRect(tint.copy(alpha = sparkleAlpha * intensity), topLeft = androidx.compose.ui.geometry.Offset(sx - 2.dp.toPx(), sy - 2.dp.toPx()), size = androidx.compose.ui.geometry.Size(4.dp.toPx(), 4.dp.toPx()))
                }
            }
            CharacterState.ERROR -> {
                // Red X or exclamation
                val shakeX = errorShake.value * 3.dp.toPx()
                drawRect(Color.Red, topLeft = androidx.compose.ui.geometry.Offset(headX + headRadius * 0.8f + shakeX, headY - headRadius * 1.2f), size = androidx.compose.ui.geometry.Size(w * 0.15f, h * 0.15f))
                // Exclamation mark
                drawRect(Color.Red, topLeft = androidx.compose.ui.geometry.Offset(headX + headRadius * 0.85f + shakeX, headY - headRadius * 1.15f), size = androidx.compose.ui.geometry.Size(2.dp.toPx(), 8.dp.toPx()))
                drawRect(Color.Red, topLeft = androidx.compose.ui.geometry.Offset(headX + headRadius * 0.85f + shakeX, headY - headRadius * 1.0f), size = androidx.compose.ui.geometry.Size(2.dp.toPx(), 2.dp.toPx()))
            }
            CharacterState.TIRED, CharacterState.WARMING -> {
                // Sweat drop
                val dropY = headY - headRadius * 1.1f
                drawRect(tint.copy(alpha = 0.6f), topLeft = androidx.compose.ui.geometry.Offset(headX + headRadius * 0.8f, dropY), size = androidx.compose.ui.geometry.Size(3.dp.toPx(), 6.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5.dp.toPx()))
            }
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
    characterName: String,
    characterState: CharacterState = CharacterState.IDLE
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

    // State-specific animations
    val thinkingPulse = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "owlThink"
    )

    val workingSpin = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "owlWork"
    )

    val happyBounce = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 800, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "owlHappy"
    )

    val errorFlash = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 150, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "owlError"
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

        // Head - turns (slower when sleeping)
        val headRadius = w * 0.14f * scale
        val turnSpeed = when (characterState) {
            CharacterState.SLEEPING -> 0.1f
            CharacterState.THINKING -> 1.5f
            CharacterState.ERROR -> 2.0f
            else -> 1.0f
        }
        val headTurnAmount = headTurn.value * 0.15f * intensity * turnSpeed
        val headX = cx + headTurnAmount
        val headY = cy - bodyRadius * 0.8f
        drawRect(tint, topLeft = androidx.compose.ui.geometry.Offset(headX - headRadius, headY - headRadius), size = androidx.compose.ui.geometry.Size(headRadius * 2f, headRadius * 2f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(headRadius * 0.5f))

        // Eyes - state-aware
        val eyeY = headY - headRadius * 0.1f
        val eyeOffset = headRadius * 0.4f
        val (isBlinking, eyeHeight, pupilSizeMult) = when (characterState) {
            CharacterState.SLEEPING -> (true, 1.dp.toPx(), 0.4f)
            CharacterState.THINKING -> ((eyeBlink.value % 1f) < 0.05f, headRadius * 0.2f, 0.3f)  // Squinting, small pupils
            CharacterState.WORKING -> ((eyeBlink.value % 1f) < 0.1f, headRadius * 0.3f, 0.4f)
            CharacterState.HAPPY -> ((eyeBlink.value % 1f) < 0.1f, headRadius * 0.35f, 0.5f)   // Wide eyes
            CharacterState.ERROR -> ((eyeBlink.value % 1f) < 0.05f, headRadius * 0.25f, 0.2f)    // Wide, tiny pupils
            CharacterState.TIRED -> ((eyeBlink.value % 1f) < 0.2f, headRadius * 0.1f, 0.4f)     // Half-closed
            CharacterState.WARMING -> ((eyeBlink.value % 1f) < 0.1f, headRadius * 0.2f, 0.4f)
            else -> ((eyeBlink.value % 1f) < 0.1f, headRadius * 0.3f, 0.4f)
        }
        val eyeWidth = headRadius * 0.3f

        // Left eye
        drawRect(tint.copy(alpha = 0.95f), topLeft = androidx.compose.ui.geometry.Offset(headX - eyeOffset - eyeWidth / 2, eyeY - eyeHeight / 2), size = androidx.compose.ui.geometry.Size(eyeWidth, eyeHeight), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
        // Right eye
        drawRect(tint.copy(alpha = 0.95f), topLeft = androidx.compose.ui.geometry.Offset(headX + eyeOffset - eyeWidth / 2, eyeY - eyeHeight / 2), size = androidx.compose.ui.geometry.Size(eyeWidth, eyeHeight), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))

        // Pupils - follow head turn, size based on state
        val pupilOffset = headTurnAmount * 0.5f
        val pupilSize = eyeWidth * pupilSizeMult
        val pupilColor = when (characterState) {
            CharacterState.ERROR -> Color.Red
            CharacterState.THINKING -> Color.Black.copy(alpha = 0.8f)
            else -> Color.Black
        }
        drawRect(pupilColor, topLeft = androidx.compose.ui.geometry.Offset(headX - eyeOffset + pupilOffset - pupilSize / 2, eyeY - pupilSize / 2), size = androidx.compose.ui.geometry.Size(pupilSize, pupilSize), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()))
        drawRect(pupilColor, topLeft = androidx.compose.ui.geometry.Offset(headX + eyeOffset + pupilOffset - pupilSize / 2, eyeY - pupilSize / 2), size = androidx.compose.ui.geometry.Size(pupilSize, pupilSize), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()))

        // Beak
        val beakPath = Path().apply {
            moveTo(headX, headY + headRadius * 0.1f)
            lineTo(headX - headRadius * 0.15f, headY + headRadius * 0.3f)
            lineTo(headX + headRadius * 0.15f, headY + headRadius * 0.3f)
            close()
        }
        drawPath(beakPath, tint.copy(alpha = 0.8f))

        // Feather ruffle (state-aware)
        val ruffleActive = when (characterState) {
            CharacterState.HAPPY -> true
            CharacterState.WARMING -> featherRuffle.value > 0.5f
            CharacterState.TIRED -> featherRuffle.value > 0.5f
            else -> featherRuffle.value > 0.5f && intensity > 0.3f
        }
        if (ruffleActive) {
            val ruffleAlpha = when (characterState) {
                CharacterState.HAPPY -> 0.7f + happyBounce.value * 0.3f
                else -> (featherRuffle.value - 0.5f) * 2f * intensity
            }
            for (i in 0..3) {
                val angle = (i * PI / 2) + featherRuffle.value * 0.2f
                val ruffleX = cx + cos(angle) * bodyRadius * 0.9f
                val ruffleY = cy + sin(angle) * bodyRadius * 0.7f
                drawRect(tint.copy(alpha = ruffleAlpha * intensity), topLeft = androidx.compose.ui.geometry.Offset(ruffleX - 2.dp.toPx(), ruffleY - 2.dp.toPx()), size = androidx.compose.ui.geometry.Size(4.dp.toPx(), 4.dp.toPx()))
            }
        }

        // State-specific visual indicators
        when (characterState) {
            CharacterState.SLEEPING -> {
                // Zzz above head
                drawRect(tint.copy(alpha = 0.6f), topLeft = androidx.compose.ui.geometry.Offset(headX + headRadius * 0.8f, headY - headRadius * 1.2f), size = androidx.compose.ui.geometry.Size(w * 0.15f, h * 0.1f))
            }
            CharacterState.THINKING -> {
                // Rotating thought spiral
                val spiralAngle = thinkingPulse.value * 2f * PI
                val spiralPath = Path().apply {
                    for (i in 0..5) {
                        val angle = spiralAngle + i * PI / 3
                        val r = headRadius * (0.8f + i * 0.15f)
                        val x = headX + cos(angle) * r
                        val y = headY - headRadius * 0.5f + sin(angle) * r
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                }
                drawPath(spiralPath, tint.copy(alpha = 0.5f + thinkingPulse.value * 0.5f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx() * scale))
            }
            CharacterState.WORKING -> {
                // Spinning feather indicator
                val spinAngle = workingSpin.value * 2f * PI
                for (i in 0..2) {
                    val angle = spinAngle + i * 2f * PI / 3
                    val x = cx + cos(angle) * bodyRadius * 0.8f
                    val y = cy + sin(angle) * bodyRadius * 0.6f
                    drawRect(tint.copy(alpha = 0.6f), topLeft = androidx.compose.ui.geometry.Offset(x - 2.dp.toPx(), y - 2.dp.toPx()), size = androidx.compose.ui.geometry.Size(4.dp.toPx(), 4.dp.toPx()))
                }
            }
            CharacterState.HAPPY -> {
                // Bounce and sparkles
                val bounceOffset = happyBounce.value * 4.dp.toPx()
                for (i in 0..4) {
                    val angle = i * 2f * PI / 5 + happyBounce.value * PI
                    val r = headRadius * 1.3f
                    val sx = headX + cos(angle) * r
                    val sy = headY - headRadius * 0.5f + sin(angle) * r - bounceOffset
                    drawRect(tint.copy(alpha = 0.8f * intensity), topLeft = androidx.compose.ui.geometry.Offset(sx - 2.dp.toPx(), sy - 2.dp.toPx()), size = androidx.compose.ui.geometry.Size(4.dp.toPx(), 4.dp.toPx()))
                }
            }
            CharacterState.ERROR -> {
                // Flashing red alert
                if (errorFlash.value > 0.5f) {
                    drawRect(Color.Red, topLeft = androidx.compose.ui.geometry.Offset(headX - headRadius, headY - headRadius), size = androidx.compose.ui.geometry.Size(headRadius * 2f, headRadius * 2f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(headRadius * 0.5f))
                }
                // Exclamation mark
                drawRect(Color.Red, topLeft = androidx.compose.ui.geometry.Offset(headX - 1.dp.toPx(), headY - headRadius * 1.3f), size = androidx.compose.ui.geometry.Size(2.dp.toPx(), 8.dp.toPx()))
                drawRect(Color.Red, topLeft = androidx.compose.ui.geometry.Offset(headX - 1.dp.toPx(), headY - headRadius * 1.15f), size = androidx.compose.ui.geometry.Size(2.dp.toPx(), 2.dp.toPx()))
            }
            CharacterState.TIRED, CharacterState.WARMING -> {
                // Drooping feathers
                drawRect(tint.copy(alpha = 0.5f), topLeft = androidx.compose.ui.geometry.Offset(headX - headRadius * 0.3f, headY + headRadius * 0.5f), size = androidx.compose.ui.geometry.Size(6.dp.toPx(), 8.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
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
    characterName: String,
    characterState: CharacterState = CharacterState.IDLE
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

    // State-specific animations
    val thinkingScan = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 800, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "robotThink"
    )

    val workingProgress = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 3000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "robotWork"
    )

    val happyDance = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "robotHappy"
    )

    val errorFlicker = infiniteTransition.animateFloat(
        initialValue = 0f,
        infiniteRepeatable(
            animation = tween(durationMillis = 100, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "robotError"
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

        // Panel glow - state-aware
        val panelAlpha = when (characterState) {
            CharacterState.SLEEPING -> 0.1f
            CharacterState.THINKING -> 0.3f + thinkingScan.value * 0.5f * intensity
            CharacterState.WORKING -> 0.3f + workingProgress.value * 0.6f * intensity
            CharacterState.HAPPY -> 0.5f + happyDance.value * 0.5f * intensity
            CharacterState.ERROR -> if (errorFlicker.value > 0.5f) 0.8f else 0.2f
            CharacterState.TIRED -> 0.2f
            else -> 0.3f + panelGlow.value * 0.4f * intensity
        }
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

        // Eyes - LED style, state-aware
        val eyeY = headRect.top + headHeight * 0.4f
        val eyeOffset = headWidth * 0.25f
        val eyeSize = headWidth * 0.12f
        
        val (eyeAlpha, eyeBlinkRate) = when (characterState) {
            CharacterState.SLEEPING -> (0.1f, false)
            CharacterState.THINKING -> (0.8f + thinkingScan.value * 0.2f, (thinkingScan.value % 1f) < 0.1f)
            CharacterState.WORKING -> (0.7f + workingProgress.value * 0.3f, (workingProgress.value % 1f) < 0.05f)
            CharacterState.HAPPY -> (1.0f, (happyDance.value % 1f) < 0.1f)
            CharacterState.ERROR -> (if (errorFlicker.value > 0.5f) 1.0f else 0.2f, (errorFlicker.value % 1f) < 0.05f)
            CharacterState.TIRED -> (0.3f, (antennaBlink.value % 1f) < 0.2f)
            else -> (if ((antennaBlink.value % 1f) < 0.1f) 0.3f else 1.0f, (antennaBlink.value % 1f) < 0.1f)
        }
        
        val eyeColor = when (characterState) {
            CharacterState.ERROR -> Color.Red.copy(alpha = eyeAlpha)
            CharacterState.THINKING -> Color.Cyan.copy(alpha = eyeAlpha)
            CharacterState.HAPPY -> Color.Green.copy(alpha = eyeAlpha)
            else -> tint.copy(alpha = eyeAlpha)
        }
        
        val isBlinking = eyeBlinkRate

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

        // Antenna - state-aware
        val antennaX = cx
        val antennaY = headRect.top - h * 0.1f
        val antennaHeight = h * 0.1f * intensity
        val antennaTopY = when (characterState) {
            CharacterState.SLEEPING -> antennaY - antennaHeight * 0.2f
            CharacterState.THINKING -> antennaY - (thinkingScan.value * 0.8f + 0.2f) * antennaHeight
            CharacterState.WORKING -> antennaY - (workingProgress.value * 0.8f + 0.2f) * antennaHeight
            CharacterState.HAPPY -> antennaY - (happyDance.value * 0.8f + 0.2f) * antennaHeight
            CharacterState.ERROR -> antennaY - (if (errorFlicker.value > 0.5f) 0.1f else 0.9f) * antennaHeight
            else -> antennaY - (antennaBlink.value * 0.5f + 0.5f) * antennaHeight
        }
        drawRect(tint, androidx.compose.ui.geometry.Rect(
            left = antennaX - 1.dp.toPx(),
            top = antennaTopY,
            right = antennaX + 1.dp.toPx(),
            bottom = antennaY
        ))

        // Antenna ball - state color
        val ballColor = when (characterState) {
            CharacterState.ERROR -> if (errorFlicker.value > 0.5f) Color.Red else Color.Red.copy(alpha = 0.3f)
            CharacterState.THINKING -> Color.Cyan.copy(alpha = 0.7f + thinkingScan.value * 0.3f)
            CharacterState.WORKING -> Color.Yellow.copy(alpha = 0.7f + workingProgress.value * 0.3f)
            CharacterState.HAPPY -> Color.Green.copy(alpha = 0.7f + happyDance.value * 0.3f)
            CharacterState.SLEEPING -> tint.copy(alpha = 0.2f)
            else -> if ((antennaBlink.value % 1f) < 0.1f) tint.copy(alpha = 0.3f) else tint
        }
        drawRect(ballColor, androidx.compose.ui.geometry.Rect(
            left = antennaX - 3.dp.toPx(),
            top = antennaTopY - 3.dp.toPx(),
            right = antennaX + 3.dp.toPx(),
            bottom = antennaTopY + 3.dp.toPx()
        ), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))

        // Arms - state-aware movement
        val armLength = bodyWidth * 0.4f
        val (armSpeed, armRange) = when (characterState) {
            CharacterState.SLEEPING -> (0.1f, 0.0f)
            CharacterState.THINKING -> (1.5f, 0.5f)
            CharacterState.WORKING -> (1.2f, 1.0f)
            CharacterState.HAPPY -> (2.0f, 1.2f)
            CharacterState.ERROR -> (3.0f, 0.3f)
            CharacterState.TIRED -> (0.3f, 0.1f)
            else -> (1.0f, 0.3f)
        }
        val armAngle = armMove.value * armRange * intensity * armSpeed
        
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

        // State-specific visual indicators
        when (characterState) {
            CharacterState.SLEEPING -> {
                // Power-down symbol
                drawRect(tint.copy(alpha = 0.5f), androidx.compose.ui.geometry.Rect(
                    left = cx - headWidth * 0.3f,
                    top = headRect.top - h * 0.15f,
                    right = cx + headWidth * 0.3f,
                    bottom = headRect.top - h * 0.05f
                ), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
            }
            CharacterState.THINKING -> {
                // Scanning line across panel
                val scanY = bodyRect.top + 4.dp.toPx() + thinkingScan.value * (bodyHeight - 16.dp.toPx())
                drawRect(Color.Cyan.copy(alpha = 0.6f), androidx.compose.ui.geometry.Rect(
                    left = cx - bodyWidth / 2 + 4.dp.toPx(),
                    top = scanY,
                    right = cx + bodyWidth / 2 - 4.dp.toPx(),
                    bottom = scanY + 2.dp.toPx()
                ))
            }
            CharacterState.WORKING -> {
                // Progress bar on panel
                val progressWidth = (bodyWidth - 8.dp.toPx()) * workingProgress.value
                drawRect(Color.Yellow.copy(alpha = 0.7f), androidx.compose.ui.geometry.Rect(
                    left = cx - bodyWidth / 2 + 4.dp.toPx(),
                    top = cy - bodyHeight / 2 + h * 0.05f + 4.dp.toPx(),
                    right = cx - bodyWidth / 2 + 4.dp.toPx() + progressWidth,
                    bottom = cy - bodyHeight / 2 + h * 0.05f + 8.dp.toPx()
                ), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
            }
            CharacterState.HAPPY -> {
                // Celebration sparkles
                for (i in 0..3) {
                    val angle = i * PI / 2 + happyDance.value * PI
                    val r = bodyWidth * 0.5f
                    val sx = cx + cos(angle) * r
                    val sy = cy + sin(angle) * r * 0.5f
                    drawRect(Color.Green.copy(alpha = 0.8f * intensity), androidx.compose.ui.geometry.Rect(
                        left = sx - 3.dp.toPx(),
                        top = sy - 3.dp.toPx(),
                        right = sx + 3.dp.toPx(),
                        bottom = sy + 3.dp.toPx()
                    ))
                }
            }
            CharacterState.ERROR -> {
                // Red border flash
                if (errorFlicker.value > 0.5f) {
                    drawRect(Color.Red, bodyRect, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx() * scale), cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx() * scale))
                }
                // Error code display
                drawRect(Color.Red, androidx.compose.ui.geometry.Rect(
                    left = cx - headWidth * 0.4f,
                    top = headRect.top - h * 0.15f,
                    right = cx + headWidth * 0.4f,
                    bottom = headRect.top - h * 0.05f
                ), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
            }
            CharacterState.TIRED, CharacterState.WARMING -> {
                // Warning indicator
                drawRect(Color.Orange.copy(alpha = 0.6f), androidx.compose.ui.geometry.Rect(
                    left = cx - headWidth * 0.3f,
                    top = headRect.top - h * 0.15f,
                    right = cx + headWidth * 0.3f,
                    bottom = headRect.top - h * 0.05f
                ), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
            }
        }
    }
}
