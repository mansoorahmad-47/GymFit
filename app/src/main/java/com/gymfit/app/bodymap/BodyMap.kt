package com.gymfit.app.bodymap

import android.content.Context
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.anim.MuscleColors
import com.gymfit.app.data.model.Muscle
import kotlinx.serialization.Serializable
import com.gymfit.app.core.AppJson
import kotlin.math.min

enum class BodySide { FRONT, BACK }

class BodyRegion(val muscle: Muscle, val halves: List<List<Offset>>)

class BodyMap(
    val width: Float,
    val height: Float,
    val outline: List<List<Offset>>,
    val front: List<BodyRegion>,
    val back: List<BodyRegion>,
) {
    fun regions(side: BodySide) = if (side == BodySide.FRONT) front else back

    /** Muscle under [p] (in map units), checking regions drawn last first. */
    fun hitTest(side: BodySide, p: Offset): Muscle? =
        regions(side).asReversed().firstOrNull { r -> r.halves.any { contains(it, p) } }?.muscle

    private fun contains(poly: List<Offset>, p: Offset): Boolean {
        var inside = false
        var j = poly.size - 1
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[j]
            if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) inside = !inside
            j = i
        }
        return inside
    }
}

@Serializable
private data class BodyMapDto(
    val width: Float,
    val height: Float,
    val outline: List<List<Float>>,
    val front: SideDto,
    val back: SideDto,
)

@Serializable
private data class SideDto(val regions: List<RegionDto>)

@Serializable
private data class RegionDto(val muscle: String, val pts: List<List<Float>>)

/** Loads assets/bodymap.json (left-half polygons, mirrored to the right at load time). */
class BodyMapRepository(private val context: Context) {
    val map: BodyMap? by lazy {
        runCatching {
            val text = context.assets.open("bodymap.json").bufferedReader().use { it.readText() }
            val dto = AppJson.decodeFromString(BodyMapDto.serializer(), text)
            fun halves(pts: List<List<Float>>): List<List<Offset>> {
                val left = pts.map { Offset(it[0], it[1]) }
                return listOf(left, left.map { Offset(dto.width - it.x, it.y) })
            }
            fun regions(s: SideDto) = s.regions.mapNotNull { r ->
                Muscle.fromId(r.muscle)?.let { BodyRegion(it, halves(r.pts)) }
            }
            BodyMap(dto.width, dto.height, halves(dto.outline), regions(dto.front), regions(dto.back))
        }.onFailure { Log.e("GymFit", "Failed to load body map", it) }.getOrNull()
    }
}

/** Closed Catmull-Rom spline through [pts]. */
fun smoothClosedPath(pts: List<Offset>): Path = Path().apply {
    val n = pts.size
    for (i in 0 until n) {
        val p0 = pts[(i - 1 + n) % n]
        val p1 = pts[i]
        val p2 = pts[(i + 1) % n]
        val p3 = pts[(i + 2) % n]
        if (i == 0) moveTo(p1.x, p1.y)
        cubicTo(
            p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f,
            p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f,
            p2.x, p2.y,
        )
    }
    close()
}

/**
 * Anatomical front or back view with [primary] muscles in red and [secondary] in amber.
 * With [onMuscleClick] set, tapping a muscle reports it and [selected] is outlined.
 */
@Composable
fun MuscleBodyMap(
    side: BodySide,
    modifier: Modifier = Modifier,
    primary: Set<Muscle> = emptySet(),
    secondary: Set<Muscle> = emptySet(),
    selected: Muscle? = null,
    onMuscleClick: ((Muscle) -> Unit)? = null,
) {
    val map = LocalAppContainer.current.bodyMap.map ?: return
    val scheme = MaterialTheme.colorScheme
    val outlineColor = scheme.surfaceContainerHighest
    val idleColor = lerp(scheme.surfaceContainerHighest, scheme.onSurface, 0.22f)
    val seamColor = scheme.surface
    val selectColor = scheme.primary
    val paths = remember(map, side) {
        map.outline.map { smoothClosedPath(it) } to
            map.regions(side).map { r -> r.muscle to r.halves.map { smoothClosedPath(it) } }
    }
    val tap = if (onMuscleClick == null) Modifier else Modifier.pointerInput(map, side) {
        detectTapGestures { pos ->
            val k = min(size.width / map.width, size.height / map.height)
            val ox = (size.width - map.width * k) / 2f
            val oy = (size.height - map.height * k) / 2f
            map.hitTest(side, Offset((pos.x - ox) / k, (pos.y - oy) / k))?.let(onMuscleClick)
        }
    }
    val described = (primary + secondary).joinToString { it.label }
    Canvas(
        modifier
            .aspectRatio(map.width / map.height)
            .then(tap)
            .semantics {
                contentDescription = buildString {
                    append(if (side == BodySide.FRONT) "Body front view" else "Body back view")
                    if (described.isNotEmpty()) append(", highlighted: $described")
                }
            },
    ) {
        val k = min(size.width / map.width, size.height / map.height)
        withTransform({
            translate((size.width - map.width * k) / 2f, (size.height - map.height * k) / 2f)
            scale(k, k, pivot = Offset.Zero)
        }) {
            paths.first.forEach { drawPath(it, outlineColor) }
            for ((muscle, halves) in paths.second) {
                val fill = when (muscle) {
                    in primary -> MuscleColors.Primary
                    in secondary -> MuscleColors.Secondary
                    else -> idleColor
                }
                halves.forEach {
                    drawPath(it, fill)
                    drawPath(it, seamColor, style = Stroke(width = 1.1f))
                }
            }
            if (selected != null) {
                paths.second.filter { it.first == selected }.forEach { (_, halves) ->
                    halves.forEach { drawPath(it, selectColor, style = Stroke(width = 2.4f)) }
                }
            }
        }
    }
}

/** Front and back views side by side with a colour legend. */
@Composable
fun BodyMapPair(
    primary: Set<Muscle>,
    secondary: Set<Muscle>,
    modifier: Modifier = Modifier,
    selected: Muscle? = null,
    onMuscleClick: ((Muscle) -> Unit)? = null,
    showLegend: Boolean = true,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            for (side in BodySide.entries) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    MuscleBodyMap(side, Modifier.fillMaxWidth().padding(horizontal = 8.dp), primary, secondary, selected, onMuscleClick)
                    Text(
                        if (side == BodySide.FRONT) "Front" else "Back",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (showLegend && (primary.isNotEmpty() || secondary.isNotEmpty())) MuscleLegend(Modifier.padding(top = 8.dp))
    }
}

@Composable
fun MuscleLegend(modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendDot(MuscleColors.Primary, "Primary")
        LegendDot(MuscleColors.Secondary, "Secondary")
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.size(10.dp)) { drawCircle(color) }
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
