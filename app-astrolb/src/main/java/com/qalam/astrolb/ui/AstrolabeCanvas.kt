package com.qalam.astrolb.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qalam.core.eink.astro.MoonPhaseInfo
import com.qalam.core.eink.astro.PrayerAndAstroEngine
import com.qalam.core.eink.astro.PrayerSchedule
import com.qalam.core.eink.astro.SolarSnapshot
import com.qalam.core.eink.theme.LocalEInkColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Procedural 1-bit Celestial Astrolabe rendered with razor-sharp vector lines for 300ppi Carta E-Ink:
 * plots live solar arc from Fajr through Isha, horizon line, live sun position, lunar illumination disc,
 * and Qibla compass vector.
 */
@Composable
fun AstrolabeSolarCanvas(
    schedule: PrayerSchedule,
    solar: SolarSnapshot,
    moon: MoonPhaseInfo,
    qiblaDeg: Double,
    modifier: Modifier = Modifier
) {
    val c = LocalEInkColors.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(c.paper)
            .border(1.5.dp, c.borderStrong)
            .padding(12.dp)
    ) {
        // Top micro-telemetry row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SOLAR ALT %+.1f° · %s".format(
                    solar.altitudeDeg,
                    if (solar.isDaylight) "DAY ARC" else "NIGHT VAULT"
                ),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = c.ink
            )
            Text(
                text = "QIBLA %03.0f° · MOON %d%%".format(qiblaDeg, moon.illuminationPercent),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = c.inkMuted
            )
        }

        Spacer(Modifier.height(6.dp))

        // Main Solar Trajectory & Celestial Rings Canvas
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(145.dp)
        ) {
            val w = size.width
            val h = size.height
            val horizonY = h * 0.72f
            val leftX = w * 0.06f
            val rightX = w * 0.94f
            val spanX = rightX - leftX
            val arcAmp = h * 0.56f

            // Subtle architectural meridian lines
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            drawLine(c.borderSubtle, Offset(w * 0.5f, 6f), Offset(w * 0.5f, h - 6f), 1.2f, pathEffect = dashEffect)
            drawLine(c.ink, Offset(leftX, horizonY), Offset(rightX, horizonY), 2.2f)

            // Concentric astrolabe reference arcs
            drawArc(
                color = c.borderSubtle,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(leftX + spanX * 0.14f, horizonY - arcAmp * 0.75f),
                size = Size(spanX * 0.72f, arcAmp * 1.50f),
                style = Stroke(width = 1.2f, pathEffect = dashEffect)
            )

            // Main cosine solar path across 24h centered on solar noon (Dhuhr)
            val path = Path()
            val steps = 80
            for (i in 0..steps) {
                val t = i.toFloat() / steps // 0..1 across day window (Fajr-1h .. Isha+1h)
                val x = leftX + spanX * t
                // Map t=0.18 -> sunrise, t=0.50 -> dhuhr peak, t=0.82 -> sunset
                val phase = ((t - 0.18f) / 0.64f) * PI
                val y = horizonY - (sin(phase) * arcAmp).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = c.ink, style = Stroke(width = 3.0f))

            // Plot prayer milestone markers along the trajectory
            val startWin = schedule.fajrHours - 0.8
            val endWin = schedule.ishaHours + 0.8
            val winSpan = (endWin - startWin).coerceAtLeast(12.0)

            fun pointForHour(hr: Double): Offset {
                val t = ((hr - startWin) / winSpan).toFloat().coerceIn(0.02f, 0.98f)
                val x = leftX + spanX * t
                val daySpan = (schedule.maghribHours - schedule.sunriseHours).coerceAtLeast(4.0)
                val p = ((hr - schedule.sunriseHours) / daySpan) * PI
                val y = (horizonY - (sin(p) * arcAmp).toFloat()).coerceIn(10f, h - 10f)
                return Offset(x, y)
            }

            for ((_, hr) in schedule.orderedEntries()) {
                val pt = pointForHour(hr)
                drawCircle(color = c.paper, radius = 5.5f, center = pt)
                drawCircle(color = c.ink, radius = 5.5f, center = pt, style = Stroke(2.2f))
            }

            // Live Sun / Night position marker
            val liveHour = if (solar.isDaylight) {
                schedule.sunriseHours + solar.dayProgress * (schedule.maghribHours - schedule.sunriseHours)
            } else {
                // Clamp gracefully into night vault
                if (solar.dayProgress < 0f) schedule.fajrHours else schedule.ishaHours
            }
            val livePt = pointForHour(liveHour)
            drawCircle(color = c.ink, radius = 10.5f, center = livePt)
            drawCircle(color = c.paper, radius = 4.2f, center = livePt)
            // Outer orbital halo around sun
            drawCircle(color = c.ink, radius = 15.5f, center = livePt, style = Stroke(1.6f))
        }

        Spacer(Modifier.height(6.dp))

        // Compact Lunar Disc + Qibla Vector Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoonPhaseDisc(moon = moon, modifier = Modifier.size(26.dp))
                Column {
                    Text(
                        text = moon.phaseName,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = c.ink
                    )
                    Text(
                        text = "AGE %.1fD · %d%% LIT".format(moon.ageDays, moon.illuminationPercent),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        color = c.inkMuted
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "QIBLA %03.0f°".format(qiblaDeg),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = c.ink
                    )
                    Text(
                        text = schedule.method.label.uppercase(),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        color = c.inkMuted
                    )
                }
                QiblaCompassMini(bearingDeg = qiblaDeg, modifier = Modifier.size(26.dp))
            }
        }
    }
}

@Composable
fun MoonPhaseDisc(moon: MoonPhaseInfo, modifier: Modifier = Modifier) {
    val c = LocalEInkColors.current
    Canvas(modifier = modifier) {
        val r = minOf(size.width, size.height) * 0.45f
        val cx = size.width / 2f
        val cy = size.height / 2f
        // Base shadow disc
        drawCircle(color = c.ink, radius = r, center = Offset(cx, cy))
        // Lit portion approximated with high-contrast 1-bit geometry
        val litFraction = (moon.illuminationPercent / 100f).coerceIn(0f, 1f)
        val waxing = moon.phaseFraction < 0.5
        if (litFraction > 0.04f) {
            drawArc(
                color = c.paper,
                startAngle = if (waxing) -90f else 90f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(cx - r, cy - r),
                size = Size(r * 2, r * 2)
            )
            val innerRx = r * kotlin.math.abs(1f - 2f * litFraction)
            val fillCol = if (litFraction < 0.5f) c.ink else c.paper
            drawOval(
                color = fillCol,
                topLeft = Offset(cx - innerRx, cy - r),
                size = Size(innerRx * 2, r * 2)
            )
        }
        drawCircle(color = c.ink, radius = r, center = Offset(cx, cy), style = Stroke(1.8f))
    }
}

@Composable
fun QiblaCompassMini(bearingDeg: Double, modifier: Modifier = Modifier) {
    val c = LocalEInkColors.current
    Canvas(modifier = modifier) {
        val r = minOf(size.width, size.height) * 0.45f
        val cx = size.width / 2f
        val cy = size.height / 2f
        drawCircle(color = c.ink, radius = r, center = Offset(cx, cy), style = Stroke(1.8f))
        val rad = Math.toRadians(bearingDeg - 90.0)
        val tip = Offset(cx + (r * 0.85f * cos(rad)).toFloat(), cy + (r * 0.85f * sin(rad)).toFloat())
        val tail = Offset(cx - (r * 0.45f * cos(rad)).toFloat(), cy - (r * 0.45f * sin(rad)).toFloat())
        drawLine(color = c.ink, start = tail, end = tip, strokeWidth = 2.6f)
        drawCircle(color = c.ink, radius = 3.2f, center = tip)
    }
}
