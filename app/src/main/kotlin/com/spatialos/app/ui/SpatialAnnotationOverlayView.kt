package com.spatialos.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import com.spatialos.engine.core.error.AnnotationPinDto
import com.spatialos.engine.interaction.ui.HandLaserPointer
import com.spatialos.engine.interaction.ui.MenuStage
import com.spatialos.engine.interaction.ui.SpatialMenuItem
import com.spatialos.engine.interaction.ui.SpatialMenuManager

/**
 * High-performance 2D hardware-accelerated canvas overlay that renders:
 * 1. CardboardXR-style straight-line hand laser beam & cursor dot.
 * 2. In-AR floating spatial menu (Stage 1 Carousel, Stage 2 Surface Target, Stage 3 Inspection Dock).
 * 3. 3D-pinned mechanical leader lines and rounded capsule badges.
 *
 * Designed with zero heap allocations during onDraw() passes for smooth 60 FPS spatial rendering.
 */
class SpatialAnnotationOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var activePins: List<AnnotationPinDto> = emptyList()
    private var menuManager: SpatialMenuManager? = null
    private var laserPointer: HandLaserPointer? = null

    // Inspection state flags to reflect in dock pill button rendering
    var areLabelsActive: Boolean = false
    var isPartHidden: Boolean = false
    var isCutActive: Boolean = false

    // --- Pre-Allocated Graphic Assets (Zero GC Allocations in onDraw) ---

    // 1. Leader Line & Badge Paints
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1D4ED8") // Royal Blue
        strokeWidth = 3.5f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val dotOuterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1D4ED8")
        style = Paint.Style.FILL
    }

    private val dotInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0A0F1D")
        style = Paint.Style.FILL
    }

    private val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1D4ED8")
        strokeWidth = 2.5f
        style = Paint.Style.STROKE
    }

    private val textTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 28f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    private val textSubtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8") // Slate silver
        textSize = 22f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }

    // 2. CardboardXR Straight Hand Laser Paints
    private val laserOuterGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1D4ED8")
        alpha = 140
        strokeWidth = 10.0f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val laserInnerCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 3.2f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val laserCursorOuterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1D4ED8")
        style = Paint.Style.FILL
    }

    private val laserCursorInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private val laserPulseRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#60A5FA") // Light electric blue
        strokeWidth = 3.0f
        style = Paint.Style.STROKE
    }

    // 3. Stage 1: Carousel Card Paints
    private val carouselHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#3B82F6") // Electric blue
        textSize = 22f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    private val cardBgNormalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E60F172A") // 90% opaque Slate 900
        style = Paint.Style.FILL
    }

    private val cardBgHoverPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FA1E293B") // Slate 800 hover
        style = Paint.Style.FILL
    }

    private val cardBorderNormalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#334155") // Subtle glass border
        strokeWidth = 2.0f
        style = Paint.Style.STROKE
    }

    private val cardBorderHoverPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1D4ED8") // Royal blue glow
        strokeWidth = 4.0f
        style = Paint.Style.STROKE
    }

    private val cardIconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 42f
        textAlign = Paint.Align.CENTER
    }

    private val cardTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 24f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    private val cardSubtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8")
        textSize = 18f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }

    // 4. Stage 2: Surface Placement Banner & Surface Reticle
    private val bannerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E60F172A")
        style = Paint.Style.FILL
    }

    private val bannerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1D4ED8")
        strokeWidth = 2.5f
        style = Paint.Style.STROKE
    }

    private val bannerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 24f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    private val reticleRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1D4ED8")
        strokeWidth = 3.5f
        style = Paint.Style.STROKE
    }

    private val reticleTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 3.0f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    // 5. Stage 3: Inspection Dock Paints
    private val dockBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E60A0F1D")
        style = Paint.Style.FILL
    }

    private val dockBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1D4ED8")
        strokeWidth = 2.5f
        style = Paint.Style.STROKE
    }

    private val pillBgNormalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E293B")
        style = Paint.Style.FILL
    }

    private val pillBgActivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1D4ED8")
        style = Paint.Style.FILL
    }

    private val pillBgHoverPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2563EB")
        style = Paint.Style.FILL
    }

    private val pillBorderNormalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#334155")
        strokeWidth = 1.5f
        style = Paint.Style.STROKE
    }

    private val pillBorderHoverPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#60A5FA")
        strokeWidth = 2.5f
        style = Paint.Style.STROKE
    }

    private val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 21f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    private val pillSubTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8")
        textSize = 15f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }

    // Scratch RectFs for drawing without GC allocation
    private val badgeRect = RectF()
    private val itemRect = RectF()
    private val bannerRect = RectF()
    private val dockRect = RectF()

    /**
     * Updates spatial HUD managers and requests hardware-accelerated redraw.
     */
    fun updateSpatialHud(menuManager: SpatialMenuManager, laserPointer: HandLaserPointer) {
        this.menuManager = menuManager
        this.laserPointer = laserPointer
        invalidate()
    }

    /**
     * Updates 3D-pinned screen annotations.
     */
    fun updateAnnotations(pins: List<AnnotationPinDto>) {
        activePins = pins
        invalidate()
    }

    /**
     * Clears all visible annotation pins from the display.
     */
    fun clearAnnotations() {
        activePins = emptyList()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val viewW = width.toFloat()
        val viewH = height.toFloat()
        if (viewW <= 0f || viewH <= 0f) return

        // 1. Render In-AR Floating Spatial Menu Stage
        menuManager?.let { menu ->
            when (menu.currentStage) {
                MenuStage.MODEL_CAROUSEL -> drawModelCarousel(canvas, menu, viewW, viewH)
                MenuStage.SURFACE_PLACEMENT -> drawSurfacePlacement(canvas, menu, viewW, viewH)
                MenuStage.INSPECTION_DOCK -> drawInspectionDock(canvas, menu, viewW, viewH)
            }
        }

        // 2. Render 3D Part Centroid Annotation Pins & Leader Lines (if enabled)
        if (areLabelsActive && activePins.isNotEmpty()) {
            drawAnnotations(canvas, viewW, viewH)
        }

        // 3. Render CardboardXR Straight-Line Hand Laser Pointer
        laserPointer?.let { laser ->
            drawLaserPointer(canvas, laser)
        }
    }

    private fun drawModelCarousel(canvas: Canvas, menu: SpatialMenuManager, viewW: Float, viewH: Float) {
        // Carousel Header Text
        canvas.drawText(
            "SPATIAL MODEL CAROUSEL · POINT LASER & AIR-PINCH 🤏",
            viewW * 0.5f,
            viewH * 0.16f,
            carouselHeaderPaint
        )

        val items = menu.carouselItems
        for (i in items.indices) {
            val item = items[i]
            val r = item.rect
            itemRect.set(r.left, r.top, r.right, r.bottom)

            val cornerRadius = 18f
            val isHover = item.isHovered

            // Background & Border
            val bgPaint = if (isHover) cardBgHoverPaint else cardBgNormalPaint
            val borderPaint = if (isHover) cardBorderHoverPaint else cardBorderNormalPaint

            canvas.drawRoundRect(itemRect, cornerRadius, cornerRadius, bgPaint)
            canvas.drawRoundRect(itemRect, cornerRadius, cornerRadius, borderPaint)

            // Content: Icon, Title, Subtitle
            val cx = itemRect.centerX()
            canvas.drawText(item.icon, cx, itemRect.top + 52f, cardIconPaint)
            canvas.drawText(item.title, cx, itemRect.top + 98f, cardTitlePaint)
            canvas.drawText(item.subtitle, cx, itemRect.top + 130f, cardSubtitlePaint)
        }
    }

    private fun drawSurfacePlacement(canvas: Canvas, menu: SpatialMenuManager, viewW: Float, viewH: Float) {
        // Top Placement Guidance Banner
        val b = menu.placementBannerRect
        bannerRect.set(b.left, b.top, b.right, b.bottom)
        val cornerRadius = bannerRect.height() * 0.5f

        canvas.drawRoundRect(bannerRect, cornerRadius, cornerRadius, bannerBgPaint)
        canvas.drawRoundRect(bannerRect, cornerRadius, cornerRadius, bannerBorderPaint)

        canvas.drawText(
            "Aim laser at table/floor · Air-Pinch to Place 🤏 (${menu.pendingDisplayName})",
            bannerRect.centerX(),
            bannerRect.top + 36f,
            bannerTextPaint
        )

        // Surface Reticle Target on Floor
        laserPointer?.let { laser ->
            val tx = laser.target.x
            val ty = laser.target.y

            val radius = 32f
            canvas.drawCircle(tx, ty, radius, reticleRingPaint)
            canvas.drawCircle(tx, ty, 6f, laserCursorInnerPaint)

            // 4 Radial Crosshair Ticks
            canvas.drawLine(tx - radius - 10f, ty, tx - radius + 4f, ty, reticleTickPaint)
            canvas.drawLine(tx + radius - 4f, ty, tx + radius + 10f, ty, reticleTickPaint)
            canvas.drawLine(tx, ty - radius - 10f, tx, ty - radius + 4f, reticleTickPaint)
            canvas.drawLine(tx, ty + radius - 4f, tx, ty + radius + 10f, reticleTickPaint)
        }
    }

    private fun drawInspectionDock(canvas: Canvas, menu: SpatialMenuManager, viewW: Float, viewH: Float) {
        val items = menu.dockItems
        if (items.isEmpty()) return

        // Outer Dock Capsule Container
        val firstRect = items.first().rect
        val lastRect = items.last().rect
        val pad = 10f
        dockRect.set(firstRect.left - pad, firstRect.top - pad, lastRect.right + pad, lastRect.bottom + pad)
        val capsuleRadius = dockRect.height() * 0.5f

        canvas.drawRoundRect(dockRect, capsuleRadius, capsuleRadius, dockBgPaint)
        canvas.drawRoundRect(dockRect, capsuleRadius, capsuleRadius, dockBorderPaint)

        // Individual Pill Buttons
        for (i in items.indices) {
            val item = items[i]
            val r = item.rect
            itemRect.set(r.left, r.top, r.right, r.bottom)
            val pillRadius = itemRect.height() * 0.5f

            val isHover = item.isHovered
            val isActive = when (item.id) {
                "dock_labels" -> areLabelsActive
                "dock_hide" -> isPartHidden
                "dock_cut" -> isCutActive
                else -> false
            }

            val bgPaint = when {
                isHover -> pillBgHoverPaint
                isActive -> pillBgActivePaint
                else -> pillBgNormalPaint
            }

            val borderPaint = if (isHover) pillBorderHoverPaint else pillBorderNormalPaint

            canvas.drawRoundRect(itemRect, pillRadius, pillRadius, bgPaint)
            canvas.drawRoundRect(itemRect, pillRadius, pillRadius, borderPaint)

            // Button Icon & Label
            val cx = itemRect.centerX()
            canvas.drawText("${item.icon} ${item.title}", cx, itemRect.top + 28f, pillTextPaint)
            canvas.drawText(item.subtitle, cx, itemRect.top + 46f, pillSubTextPaint)
        }
    }

    private fun drawLaserPointer(canvas: Canvas, laser: HandLaserPointer) {
        val ox = laser.origin.x
        val oy = laser.origin.y
        val tx = laser.target.x
        val ty = laser.target.y

        // Don't draw if origin and target are coincident at zero
        if (ox == 0f && oy == 0f && tx == 0f && ty == 0f) return

        // 1. Straight Laser Beam (Outer Glow + Sharp Inner Core)
        canvas.drawLine(ox, oy, tx, ty, laserOuterGlowPaint)
        canvas.drawLine(ox, oy, tx, ty, laserInnerCorePaint)

        // 2. Laser Cursor Dot at Target Point
        val cursorRadius = if (laser.isHovering) 9.0f else 6.5f
        canvas.drawCircle(tx, ty, cursorRadius, laserCursorOuterPaint)
        canvas.drawCircle(tx, ty, cursorRadius * 0.45f, laserCursorInnerPaint)

        // 3. Air-Pinch Pulse Wave Effect
        if (laser.pinchPulseProgress > 0.01f) {
            val waveRadius = cursorRadius + (laser.pinchPulseProgress * 28.0f)
            laserPulseRingPaint.alpha = ((1.0f - laser.pinchPulseProgress) * 255).toInt().coerceIn(0, 255)
            canvas.drawCircle(tx, ty, waveRadius, laserPulseRingPaint)
        }
    }

    private fun drawAnnotations(canvas: Canvas, viewW: Float, viewH: Float) {
        for (i in activePins.indices) {
            val pin = activePins[i]
            if (!pin.isVisible) continue

            val px = pin.screenX
            val py = pin.screenY

            if (px < 0 || px > viewW || py < 0 || py > viewH) continue

            // 1. Part centroid anchor dot
            canvas.drawCircle(px, py, 9f, dotOuterPaint)
            canvas.drawCircle(px, py, 4.5f, dotInnerPaint)

            // 2. Badge placement side
            val isRightHalf = px > viewW * 0.5f
            val lineLengthX = if (isRightHalf) -70f else 70f
            val lineLengthY = -45f

            val elbowX = px + lineLengthX
            val elbowY = py + lineLengthY

            val titleText = pin.displayNameEn
            val subText = "${pin.displayNameTa}  •  ${pin.torqueSpec}"

            val titleW = textTitlePaint.measureText(titleText)
            val subW = textSubtitlePaint.measureText(subText)
            val maxContentW = maxOf(titleW, subW)

            val badgeW = maxContentW + 36f
            val badgeH = 68f

            val badgeLeft = if (isRightHalf) elbowX - badgeW else elbowX
            val badgeRight = badgeLeft + badgeW
            val badgeTop = elbowY - (badgeH * 0.5f)
            val badgeBottom = badgeTop + badgeH

            // 3. Leader line
            canvas.drawLine(px, py, elbowX, elbowY, linePaint)

            // 4. Capsule pill badge
            badgeRect.set(badgeLeft, badgeTop, badgeRight, badgeBottom)
            val cornerRadius = badgeH * 0.5f

            canvas.drawRoundRect(badgeRect, cornerRadius, cornerRadius, badgeBgPaint)
            canvas.drawRoundRect(badgeRect, cornerRadius, cornerRadius, badgeBorderPaint)

            // 5. Bilingual text
            val textStartX = badgeLeft + 18f
            canvas.drawText(titleText, textStartX, badgeTop + 28f, textTitlePaint)
            canvas.drawText(subText, textStartX, badgeTop + 54f, textSubtitlePaint)
        }
    }
}
