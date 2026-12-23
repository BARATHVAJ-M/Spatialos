package com.spatialos.engine.interaction.ui

import com.spatialos.engine.core.math.Vector2f

/**
 * Stage in the in-AR spatial interaction workflow.
 */
enum class MenuStage {
    /** Stage 1: Floating carousel presenting 5 models for selection. */
    MODEL_CAROUSEL,

    /** Stage 2: Prompting user to aim straight laser line at tabletop/floor and air-pinch to place. */
    SURFACE_PLACEMENT,

    /** Stage 3: Interactive dock hovering above placed model with inspection controls. */
    INSPECTION_DOCK
}

/**
 * Discrete action dispatched when the user pinches while aiming at a spatial menu element or surface.
 */
sealed class SpatialMenuAction {
    data class SelectModel(val assetPath: String, val displayName: String) : SpatialMenuAction()
    data class PlaceModel(val screenX: Float, val screenY: Float) : SpatialMenuAction()
    object ToggleLabels : SpatialMenuAction()
    object ToggleHide : SpatialMenuAction()
    object ToggleCut : SpatialMenuAction()
    object Rotate45 : SpatialMenuAction()
    object OpenModelCarousel : SpatialMenuAction()
    object ClearModel : SpatialMenuAction()
}

/**
 * Lightweight 2D bounding rectangle with zero allocations.
 */
data class SpatialRect(
    var left: Float = 0f,
    var top: Float = 0f,
    var right: Float = 0f,
    var bottom: Float = 0f
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f

    fun contains(x: Float, y: Float): Boolean =
        x >= left && x <= right && y >= top && y <= bottom

    fun set(l: Float, t: Float, r: Float, b: Float) {
        left = l
        top = t
        right = r
        bottom = b
    }
}

/**
 * Interactive card or pill button rendered in the in-AR spatial menu.
 */
data class SpatialMenuItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: String,
    val assetPath: String? = null,
    val rect: SpatialRect = SpatialRect(),
    var isHovered: Boolean = false,
    var isSelected: Boolean = false
)

/**
 * Central state machine and layout manager governing the in-AR spatial floating menu.
 *
 * Directs the transition between:
 * - Stage 1 (Model Carousel)
 * - Stage 2 (Surface Placement)
 * - Stage 3 (Inspection Dock)
 *
 * Evaluates laser pointer ray collisions and dispatches high-level [SpatialMenuAction] events
 * on index-thumb air pinches.
 */
class SpatialMenuManager {

    var currentStage: MenuStage = MenuStage.MODEL_CAROUSEL
        private set

    /** Currently selected 3D model asset path and title pending placement. */
    var pendingAssetPath: String = "models/turbofan.glb"
        private set
    var pendingDisplayName: String = "Commercial Turbofan Jet Engine"
        private set

    /** Currently hovered item, if any. */
    var hoveredItem: SpatialMenuItem? = null
        private set

    // Stage 1: 5 Model Carousel Items
    val carouselItems = listOf(
        SpatialMenuItem(
            id = "model_turbofan",
            title = "Aviation Turbofan",
            subtitle = "43 MB · 57 Nodes",
            icon = "✈️",
            assetPath = "models/turbofan.glb"
        ),
        SpatialMenuItem(
            id = "model_v8",
            title = "V8 Engine Block",
            subtitle = "64 MB · 161 Nodes",
            icon = "⚙️",
            assetPath = "models/v8_engine.glb"
        ),
        SpatialMenuItem(
            id = "model_2jz",
            title = "Toyota 2JZ Twin-Turbo",
            subtitle = "6.8 MB · Inline-6",
            icon = "🏎️",
            assetPath = "models/toyota_2jz.glb"
        ),
        SpatialMenuItem(
            id = "model_engine",
            title = "Car Powertrain",
            subtitle = "11.7 MB · DOHC I4",
            icon = "🚗",
            assetPath = "models/engine.glb"
        ),
        SpatialMenuItem(
            id = "model_helmet",
            title = "Sci-Fi Helmet",
            subtitle = "3.7 MB · Modular",
            icon = "🪖",
            assetPath = "models/helmet.glb"
        )
    )

    // Stage 3: Inspection Dock Items
    val dockItems = listOf(
        SpatialMenuItem(id = "dock_labels", title = "LABELS", subtitle = "Annotations", icon = "🏷️"),
        SpatialMenuItem(id = "dock_hide", title = "HIDE", subtitle = "Outer Casing", icon = "👁️"),
        SpatialMenuItem(id = "dock_cut", title = "CUT", subtitle = "Cross Section", icon = "✂️"),
        SpatialMenuItem(id = "dock_rotate", title = "ROTATE", subtitle = "+45° Yaw", icon = "🔄"),
        SpatialMenuItem(id = "dock_models", title = "MODELS", subtitle = "Change Engine", icon = "📁"),
        SpatialMenuItem(id = "dock_clear", title = "CLEAR", subtitle = "Reset Scene", icon = "🗑️")
    )

    // Placement guidance banner rect (Stage 2)
    val placementBannerRect = SpatialRect()

    /**
     * Switches the active workflow stage.
     */
    fun setStage(stage: MenuStage) {
        currentStage = stage
        hoveredItem = null
    }

    /**
     * Sets the chosen model asset path and switches to surface placement stage.
     */
    fun selectModelForPlacement(assetPath: String, displayName: String) {
        pendingAssetPath = assetPath
        pendingDisplayName = displayName
        setStage(MenuStage.SURFACE_PLACEMENT)
    }

    /**
     * Updates layout geometry and tests laser beam intersections against visible elements.
     *
     * @param viewportWidth Screen width in pixels.
     * @param viewportHeight Screen height in pixels.
     * @param laserTarget Current screen-space impact point of the laser pointer.
     */
    fun update(
        viewportWidth: Int,
        viewportHeight: Int,
        laserTarget: Vector2f
    ) {
        val w = viewportWidth.toFloat().coerceAtLeast(1f)
        val h = viewportHeight.toFloat().coerceAtLeast(1f)

        hoveredItem = null

        when (currentStage) {
            MenuStage.MODEL_CAROUSEL -> {
                // Layout 5 cards horizontally across upper-middle screen (85% max width)
                val totalWidth = w * 0.88f
                val startX = (w - totalWidth) * 0.5f
                val spacing = 14f
                val count = carouselItems.size
                val cardWidth = (totalWidth - spacing * (count - 1)) / count
                val cardHeight = (h * 0.38f).coerceIn(160f, 260f)
                val cardTop = h * 0.22f

                for (i in 0 until count) {
                    val item = carouselItems[i]
                    val l = startX + i * (cardWidth + spacing)
                    val t = cardTop
                    val r = l + cardWidth
                    val b = t + cardHeight
                    item.rect.set(l, t, r, b)

                    val isHover = item.rect.contains(laserTarget.x, laserTarget.y)
                    item.isHovered = isHover
                    if (isHover) {
                        hoveredItem = item
                    }
                }
            }

            MenuStage.SURFACE_PLACEMENT -> {
                // Top guidance banner
                val bannerW = (w * 0.60f).coerceIn(400f, 800f)
                val bannerH = 56f
                val bannerL = (w - bannerW) * 0.5f
                val bannerT = 24f
                placementBannerRect.set(bannerL, bannerT, bannerL + bannerW, bannerT + bannerH)
            }

            MenuStage.INSPECTION_DOCK -> {
                // Sleek bottom dock capsule holding 6 buttons
                val totalWidth = (w * 0.85f).coerceIn(600f, 1100f)
                val startX = (w - totalWidth) * 0.5f
                val spacing = 10f
                val count = dockItems.size
                val pillWidth = (totalWidth - spacing * (count - 1)) / count
                val pillHeight = 52f
                val pillTop = h - pillHeight - 24f

                for (i in 0 until count) {
                    val item = dockItems[i]
                    val l = startX + i * (pillWidth + spacing)
                    val t = pillTop
                    val r = l + pillWidth
                    val b = t + pillHeight
                    item.rect.set(l, t, r, b)

                    val isHover = item.rect.contains(laserTarget.x, laserTarget.y)
                    item.isHovered = isHover
                    if (isHover) {
                        hoveredItem = item
                    }
                }
            }
        }
    }

    /**
     * Dispatches an action event when the user performs an air-pinch gesture.
     *
     * @param laserTarget The impact coordinate where the air-pinch occurred.
     * @return Resulting [SpatialMenuAction] or null if no action was triggered.
     */
    fun handlePinch(laserTarget: Vector2f): SpatialMenuAction? {
        when (currentStage) {
            MenuStage.MODEL_CAROUSEL -> {
                val hit = hoveredItem
                if (hit != null && hit.assetPath != null) {
                    selectModelForPlacement(hit.assetPath, hit.title)
                    return SpatialMenuAction.SelectModel(hit.assetPath, hit.title)
                }
            }

            MenuStage.SURFACE_PLACEMENT -> {
                // Air pinch on detected surface triggers placement at laser coordinates
                return SpatialMenuAction.PlaceModel(laserTarget.x, laserTarget.y)
            }

            MenuStage.INSPECTION_DOCK -> {
                val hit = hoveredItem
                if (hit != null) {
                    return when (hit.id) {
                        "dock_labels" -> SpatialMenuAction.ToggleLabels
                        "dock_hide" -> SpatialMenuAction.ToggleHide
                        "dock_cut" -> SpatialMenuAction.ToggleCut
                        "dock_rotate" -> SpatialMenuAction.Rotate45
                        "dock_models" -> {
                            setStage(MenuStage.MODEL_CAROUSEL)
                            SpatialMenuAction.OpenModelCarousel
                        }
                        "dock_clear" -> {
                            setStage(MenuStage.MODEL_CAROUSEL)
                            SpatialMenuAction.ClearModel
                        }
                        else -> null
                    }
                }
            }
        }
        return null
    }

    /**
     * Resets the menu manager to default stage.
     */
    fun reset() {
        currentStage = MenuStage.MODEL_CAROUSEL
        hoveredItem = null
    }
}
