package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.calculator.FluidLimitEvaluation
import com.example.domain.model.FluidStatusZone
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalSagitaClinicalColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * SAGITA Circular Fluid Progress Gauge.
 *
 * Strictly reflects frozen hydration status zones:
 * - Green (< 80% daily limit)
 * - Yellow (80% - 100% daily limit)
 * - Red (> 100% daily limit)
 */
@Composable
fun FluidProgressRing(
    evaluation: FluidLimitEvaluation,
    modifier: Modifier = Modifier,
    ringSize: Dp = 224.dp,
    strokeWidth: Dp = 18.dp
) {
    val clinicalColors = LocalSagitaClinicalColors.current
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val tickColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)

    val targetRingColor = when (evaluation.zone) {
        FluidStatusZone.GREEN -> clinicalColors.zoneGreen
        FluidStatusZone.YELLOW -> clinicalColors.zoneYellow
        FluidStatusZone.RED -> clinicalColors.zoneRed
    }
    val targetBadgeBg = when (evaluation.zone) {
        FluidStatusZone.GREEN -> clinicalColors.zoneGreenContainer
        FluidStatusZone.YELLOW -> clinicalColors.zoneYellowContainer
        FluidStatusZone.RED -> clinicalColors.zoneRedContainer
    }
    val targetBadgeFg = when (evaluation.zone) {
        FluidStatusZone.GREEN -> clinicalColors.zoneGreenOnContainer
        FluidStatusZone.YELLOW -> clinicalColors.zoneYellowOnContainer
        FluidStatusZone.RED -> clinicalColors.zoneRedOnContainer
    }

    val animatedColor by animateColorAsState(
        targetValue = targetRingColor,
        label = "fluid_ring_color"
    )
    val clampedProgress = evaluation.ratio.toFloat().coerceIn(0f, 1f)
    val animatedSweep by animateFloatAsState(
        targetValue = clampedProgress * 300f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "fluid_ring_sweep"
    )

    val ringCd = "${stringResource(R.string.cd_fluid_ring)}: ${evaluation.consumedMl} dari ${evaluation.dailyLimitMl} mL, ${evaluation.percentInt} persen, status ${evaluation.zone.labelId}"

    Column(
        modifier = modifier
            .testTag("fluid_progress_ring")
            .semantics(mergeDescendants = true) { contentDescription = ringCd },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(ringSize),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = strokeWidth.toPx()
                val inset = strokePx / 2f + 10.dp.toPx()
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val topLeft = Offset(inset, inset)
                val startAngle = 120f
                val maxSweep = 300f

                // Outer subtle clinical tick marks every 10% (0..100%)
                val center = Offset(size.width / 2f, size.height / 2f)
                val outerRadius = (size.minDimension / 2f) - 2.dp.toPx()
                for (step in 0..10) {
                    val deg = startAngle + (maxSweep * (step / 10f))
                    val rad = deg * (PI / 180.0)
                    val isThreshold = step == 8 || step == 10
                    val innerR = outerRadius - if (isThreshold) 8.dp.toPx() else 4.dp.toPx()
                    val startPt = Offset(
                        x = center.x + (cos(rad) * innerR).toFloat(),
                        y = center.y + (sin(rad) * innerR).toFloat()
                    )
                    val endPt = Offset(
                        x = center.x + (cos(rad) * outerRadius).toFloat(),
                        y = center.y + (sin(rad) * outerRadius).toFloat()
                    )
                    drawLine(
                        color = when (step) {
                            8 -> clinicalColors.zoneYellow
                            10 -> clinicalColors.zoneRed
                            else -> tickColor
                        },
                        start = startPt,
                        end = endPt,
                        strokeWidth = if (isThreshold) 2.5.dp.toPx() else 1.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Background arc track
                drawArc(
                    color = trackColor,
                    startAngle = startAngle,
                    sweepAngle = maxSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )

                // Soft ambient halo behind active arc
                if (animatedSweep > 0f) {
                    drawArc(
                        color = animatedColor.copy(alpha = 0.22f),
                        startAngle = startAngle,
                        sweepAngle = animatedSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx + 8.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // Primary hydration progress arc
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                animatedColor.copy(alpha = 0.85f),
                                animatedColor,
                                animatedColor
                            ),
                            center = center
                        ),
                        startAngle = startAngle,
                        sweepAngle = animatedSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }

            // Center precision clinical telemetry readout
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = targetBadgeBg
                ) {
                    Text(
                        text = "${evaluation.percentInt}%",
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = targetBadgeFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${evaluation.consumedMl}",
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 34.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "mL / ${evaluation.dailyLimitMl} mL",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                val deltaText = if (evaluation.excessMl > 0) {
                    "+${evaluation.excessMl} mL berlebih"
                } else {
                    "Sisa ${evaluation.remainingMl} mL"
                }
                Text(
                    text = deltaText,
                    style = MaterialTheme.typography.labelMedium,
                    color = animatedColor
                )
            }
        }

        // Zone status & interval divider pill row below gauge
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .background(targetBadgeBg, RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = evaluation.zone.labelId,
                    style = MaterialTheme.typography.labelMedium,
                    color = targetBadgeFg
                )
            }
            Box(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "Pembagi ${evaluation.intervalDays} Hari",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}
