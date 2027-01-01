package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.domain.model.FloorCode
import com.example.domain.model.FluidStatusZone
import com.example.domain.model.TeamCode
import com.example.domain.model.UserRole
import com.example.ui.theme.LocalSagitaClinicalColors

@Composable
fun FloorTeamBadge(
    floor: FloorCode,
    team: TeamCode,
    modifier: Modifier = Modifier
) {
    val clinicalColors = LocalSagitaClinicalColors.current
    val accent = when (floor) {
        FloorCode.FLOOR_1 -> clinicalColors.floorOne
        FloorCode.FLOOR_2 -> clinicalColors.floorTwo
        FloorCode.ALL -> MaterialTheme.colorScheme.primary
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = accent.copy(alpha = 0.14f)
    ) {
        Text(
            text = if (team == TeamCode.NONE) floor.labelId else "${floor.shortCode} • ${team.labelId}",
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun RolePillBadge(
    role: UserRole,
    legacyPjFlag: Boolean? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Text(
                text = role.labelId,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
        if (legacyPjFlag == true) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.tertiaryContainer
            ) {
                Text(
                    text = "Legacy PJ",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun ZoneDotBadge(
    zone: FluidStatusZone,
    percentInt: Int,
    modifier: Modifier = Modifier
) {
    val clinicalColors = LocalSagitaClinicalColors.current
    val (dotColor, bgColor, fgColor) = when (zone) {
        FluidStatusZone.GREEN -> Triple(
            clinicalColors.zoneGreen,
            clinicalColors.zoneGreenContainer,
            clinicalColors.zoneGreenOnContainer
        )
        FluidStatusZone.YELLOW -> Triple(
            clinicalColors.zoneYellow,
            clinicalColors.zoneYellowContainer,
            clinicalColors.zoneYellowOnContainer
        )
        FluidStatusZone.RED -> Triple(
            clinicalColors.zoneRed,
            clinicalColors.zoneRedContainer,
            clinicalColors.zoneRedOnContainer
        )
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = "$percentInt%",
                style = MaterialTheme.typography.labelSmall,
                color = fgColor
            )
        }
    }
}

@Composable
fun OfflineQueueStatusChip(
    pendingCount: Int,
    modifier: Modifier = Modifier
) {
    val clinicalColors = LocalSagitaClinicalColors.current
    val hasPending = pendingCount > 0
    val containerColor = if (hasPending) clinicalColors.zoneYellowContainer else clinicalColors.zoneGreenContainer
    val contentColor = if (hasPending) clinicalColors.zoneYellowOnContainer else clinicalColors.zoneGreenOnContainer

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = if (hasPending) Icons.Outlined.CloudUpload else Icons.Outlined.CloudDone,
                contentDescription = if (hasPending) "Antrean tulis offline aktif" else "Data tersinkron dengan cloud",
                tint = contentColor,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = if (hasPending) "Antrean: $pendingCount" else "Sinkron Cloud",
                style = MaterialTheme.typography.labelSmall,
                color = contentColor
            )
        }
    }
}

@Composable
fun WibClockBadge(
    wibText: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Schedule,
                contentDescription = "Waktu Indonesia Barat",
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = wibText,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor
            )
        }
    }
}
