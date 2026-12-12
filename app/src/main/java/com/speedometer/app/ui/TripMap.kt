package com.speedometer.app.ui

import android.content.Context
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.GradientDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.speedometer.app.R
import com.speedometer.app.data.TripPoint
import com.speedometer.app.ui.theme.SpeedoLime
import com.speedometer.app.ui.theme.SpeedoMuted
import org.osmdroid.config.Configuration
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import kotlin.math.roundToInt

/**
 * osmdroid map with the recorded route, start/finish dots and the OSM attribution.
 * The tile layer is darkened with a color filter so the bright overlay line keeps
 * full contrast.
 */
@Composable
fun TripMap(
    points: List<TripPoint>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapHolder = remember { arrayOfNulls<MapView>(1) }
    val appliedHash = remember { intArrayOf(Int.MIN_VALUE) }

    remember(context) {
        Configuration.getInstance().apply {
            userAgentValue = context.packageName
            load(context, context.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapHolder[0]?.onResume()
                Lifecycle.Event.ON_PAUSE -> mapHolder[0]?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapHolder[0]?.onPause()
            mapHolder[0]?.onDetach()
        }
    }

    Box(modifier = modifier.background(Color.Black).clipToBounds()) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds(),
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(org.osmdroid.tileprovider.tilesource.TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
                    setTilesScaledToDpi(true)
                    setUseDataConnection(true)
                    minZoomLevel = 3.0
                    maxZoomLevel = 19.0
                    setBackgroundColor(android.graphics.Color.BLACK)
                    overlayManager.tilesOverlay.setColorFilter(
                        PorterDuffColorFilter(0x73000000, PorterDuff.Mode.SRC_ATOP)
                    )
                    controller.setZoom(15.0)
                    runCatching {
                        overlays.filterIsInstance<CopyrightOverlay>()
                            .forEach { it.isEnabled = false }
                    }
                    mapHolder[0] = this
                    post {
                        runCatching {
                            overlays.filterIsInstance<CopyrightOverlay>()
                                .forEach { it.isEnabled = false }
                        }
                        mapHolder[0]?.onResume()
                    }
                }
            },
            update = { map ->
                mapHolder[0] = map
                val hash = points.hashCode()
                if (hash != appliedHash[0]) {
                    appliedHash[0] = hash
                    renderRoute(map, points)
                }
            }
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.62f))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = stringResource(R.string.map_attribution),
                style = MaterialTheme.typography.labelSmall,
                color = SpeedoMuted
            )
        }
    }
}

private fun renderRoute(map: MapView, points: List<TripPoint>) {
    map.overlays.removeAll { it is Polyline || it is Marker }
    if (points.isEmpty()) {
        map.invalidate()
        return
    }

    val density = map.context.resources.displayMetrics.density
    val geo = points.map { GeoPoint(it.lat, it.lon) }

    val casing = Polyline(map).apply {
        setPoints(geo)
        outlinePaint.apply {
            color = android.graphics.Color.BLACK
            strokeWidth = 9f * density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    }
    val route = Polyline(map).apply {
        setPoints(geo)
        outlinePaint.apply {
            color = SpeedoLime.toArgb()
            strokeWidth = 5f * density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    }
    map.overlays.add(casing)
    map.overlays.add(route)

    map.overlays.add(
        Marker(map).apply {
            position = geo.first()
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = dotMarker(map.context, SpeedoLime.toArgb(), 20f)
            title = null
            snippet = null
            setOnMarkerClickListener { _, _ -> true }
        }
    )
    if (geo.size > 1) {
        map.overlays.add(
            Marker(map).apply {
                position = geo.last()
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = dotMarker(map.context, android.graphics.Color.WHITE, 18f)
                title = null
                snippet = null
                setOnMarkerClickListener { _, _ -> true }
            }
        )
    }

    if (geo.size == 1) {
        map.controller.setZoom(16.0)
        map.controller.setCenter(geo.first())
    } else {
        map.controller.setCenter(geo.first())
        map.controller.setZoom(15.0)
        val padding = (54 * density).roundToInt()
        map.post {
            map.zoomToBoundingBox(BoundingBox.fromGeoPoints(geo), false, padding, 18.0, 800L)
            map.invalidate()
        }
    }
    map.invalidate()
}

private fun dotMarker(context: Context, fill: Int, sizeDp: Float): GradientDrawable {
    val density = context.resources.displayMetrics.density
    val size = (sizeDp * density).roundToInt()
    val stroke = (3f * density).roundToInt()
    return GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(fill)
        setStroke(stroke, android.graphics.Color.BLACK)
        setSize(size, size)
        setBounds(0, 0, size, size)
    }
}
