package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Custom flagship geometric icon set for Flux.
 * Designed with uniform 1.85–2.0dp optical strokes, rounded caps & joins,
 * generous internal whitespace, and crisp 24dp grid alignment.
 */
object FluxIcons {

    private val Ink = SolidColor(Color.Black)

    private inline fun strokeIcon(
        name: String,
        strokeWidth: Float = 1.9f,
        block: ImageVector.Builder.(Float) -> Unit
    ): ImageVector = ImageVector.Builder(
        name = "FluxIcons.$name",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply { block(strokeWidth) }.build()

    private inline fun ImageVector.Builder.strokePath(
        strokeWidth: Float = 1.9f,
        block: PathBuilder.() -> Unit
    ) {
        path(
            fill = null,
            stroke = Ink,
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block
        )
    }

    private inline fun ImageVector.Builder.fillPath(
        fillType: PathFillType = PathFillType.NonZero,
        block: PathBuilder.() -> Unit
    ) {
        path(
            fill = Ink,
            pathFillType = fillType,
            pathBuilder = block
        )
    }

    /** Geometric rounded search magnifier */
    val Search: ImageVector by lazy {
        strokeIcon("Search", 2.0f) { sw ->
            strokePath(sw) {
                moveTo(10.75f, 3.75f)
                arcTo(7f, 7f, 0f, true, true, 10.74f, 3.75f)
                close()
            }
            strokePath(sw) {
                moveTo(15.9f, 15.9f)
                lineTo(20.25f, 20.25f)
            }
        }
    }

    /** Sleek organic curved phone handset outline */
    val Phone: ImageVector by lazy {
        strokeIcon("Phone", 1.9f) { sw ->
            strokePath(sw) {
                moveTo(6.62f, 3.8f)
                curveTo(6.1f, 3.8f, 5.55f, 4.02f, 5.15f, 4.42f)
                lineTo(4.25f, 5.32f)
                curveTo(3.42f, 6.15f, 3.25f, 7.45f, 3.75f, 8.65f)
                curveTo(5.15f, 12.1f, 7.65f, 15.05f, 10.95f, 17.3f)
                curveTo(12.2f, 18.15f, 13.75f, 19.1f, 15.35f, 19.8f)
                curveTo(16.55f, 20.3f, 17.85f, 20.12f, 18.68f, 19.3f)
                lineTo(19.58f, 18.4f)
                curveTo(20.35f, 17.62f, 20.35f, 16.38f, 19.58f, 15.6f)
                lineTo(17.55f, 13.58f)
                curveTo(16.82f, 12.85f, 15.62f, 12.85f, 14.88f, 13.58f)
                lineTo(14.12f, 14.34f)
                curveTo(13.8f, 14.66f, 13.3f, 14.72f, 12.9f, 14.48f)
                curveTo(11.42f, 13.58f, 10.12f, 12.28f, 9.22f, 10.8f)
                curveTo(8.98f, 10.4f, 9.04f, 9.9f, 9.36f, 9.58f)
                lineTo(10.12f, 8.82f)
                curveTo(10.85f, 8.08f, 10.85f, 6.88f, 10.12f, 6.15f)
                lineTo(8.1f, 4.12f)
                curveTo(7.7f, 3.9f, 7.16f, 3.8f, 6.62f, 3.8f)
                close()
            }
        }
    }

    /** Rounded squircle video camera with geometric lens */
    val VideoCall: ImageVector by lazy {
        strokeIcon("VideoCall", 1.95f) { sw ->
            strokePath(sw) {
                moveTo(5.6f, 6.2f)
                lineTo(12.8f, 6.2f)
                curveTo(14.55f, 6.2f, 15.8f, 7.45f, 15.8f, 9.2f)
                lineTo(15.8f, 14.8f)
                curveTo(15.8f, 16.55f, 14.55f, 17.8f, 12.8f, 17.8f)
                lineTo(5.6f, 17.8f)
                curveTo(3.85f, 17.8f, 2.6f, 16.55f, 2.6f, 14.8f)
                lineTo(2.6f, 9.2f)
                curveTo(2.6f, 7.45f, 3.85f, 6.2f, 5.6f, 6.2f)
                close()
            }
            strokePath(sw) {
                moveTo(15.9f, 10.35f)
                lineTo(19.95f, 7.95f)
                curveTo(20.6f, 7.56f, 21.4f, 8.02f, 21.4f, 8.78f)
                lineTo(21.4f, 15.22f)
                curveTo(21.4f, 15.98f, 20.6f, 16.44f, 19.95f, 16.05f)
                lineTo(15.9f, 13.65f)
            }
        }
    }

    /** Diagonal sleek attachment paperclip */
    val Paperclip: ImageVector by lazy {
        strokeIcon("Paperclip", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(15.65f, 6.35f)
                lineTo(8.9f, 13.1f)
                curveTo(8.05f, 13.95f, 8.05f, 15.32f, 8.9f, 16.17f)
                curveTo(9.75f, 17.02f, 11.12f, 17.02f, 11.97f, 16.17f)
                lineTo(18.72f, 9.42f)
                curveTo(20.42f, 7.72f, 20.42f, 4.97f, 18.72f, 3.27f)
                curveTo(17.02f, 1.57f, 14.27f, 1.57f, 12.57f, 3.27f)
                lineTo(5.82f, 10.02f)
                curveTo(3.27f, 12.57f, 3.27f, 16.7f, 5.82f, 19.25f)
                curveTo(8.37f, 21.8f, 12.5f, 21.8f, 15.05f, 19.25f)
                lineTo(20.1f, 14.2f)
            }
        }
    }

    /** Rounded sticker face with folded bottom-right corner */
    val StickerFace: ImageVector by lazy {
        strokeIcon("StickerFace", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(7.2f, 3.8f)
                lineTo(16.8f, 3.8f)
                curveTo(18.7f, 3.8f, 20.2f, 5.3f, 20.2f, 7.2f)
                lineTo(20.2f, 14.2f)
                lineTo(14.2f, 20.2f)
                lineTo(7.2f, 20.2f)
                curveTo(5.3f, 20.2f, 3.8f, 18.7f, 3.8f, 16.8f)
                lineTo(3.8f, 7.2f)
                curveTo(3.8f, 5.3f, 5.3f, 3.8f, 7.2f, 3.8f)
                close()
            }
            strokePath(sw) {
                moveTo(14.2f, 20.2f)
                lineTo(14.2f, 16.2f)
                curveTo(14.2f, 15.1f, 15.1f, 14.2f, 16.2f, 14.2f)
                lineTo(20.2f, 14.2f)
            }
            fillPath {
                moveTo(9.0f, 9.6f)
                arcTo(1.1f, 1.1f, 0f, true, true, 8.99f, 9.6f)
                close()
                moveTo(14.8f, 9.6f)
                arcTo(1.1f, 1.1f, 0f, true, true, 14.79f, 9.6f)
                close()
            }
            strokePath(1.7f) {
                moveTo(8.8f, 13.6f)
                curveTo(9.6f, 14.8f, 11.4f, 15.2f, 12.9f, 14.4f)
            }
        }
    }

    /** Minimalist rounded-square camera lens */
    val Camera: ImageVector by lazy {
        strokeIcon("Camera", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(7.4f, 4.2f)
                lineTo(16.6f, 4.2f)
                curveTo(18.6f, 4.2f, 19.8f, 5.4f, 19.8f, 7.4f)
                lineTo(19.8f, 16.6f)
                curveTo(19.8f, 18.6f, 18.6f, 19.8f, 16.6f, 19.8f)
                lineTo(7.4f, 19.8f)
                curveTo(5.4f, 19.8f, 4.2f, 18.6f, 4.2f, 16.6f)
                lineTo(4.2f, 7.4f)
                curveTo(4.2f, 5.4f, 5.4f, 4.2f, 7.4f, 4.2f)
                close()
            }
            strokePath(sw) {
                moveTo(12f, 8.4f)
                arcTo(3.6f, 3.6f, 0f, true, true, 11.99f, 8.4f)
                close()
            }
        }
    }

    /** Filled camera glyph for floating avatar badge */
    val CameraFilled: ImageVector by lazy {
        strokeIcon("CameraFilled", 1.8f) {
            fillPath {
                moveTo(9.2f, 5.2f)
                lineTo(14.8f, 5.2f)
                lineTo(16.1f, 7.0f)
                lineTo(18.6f, 7.0f)
                curveTo(19.9f, 7.0f, 21.0f, 8.1f, 21.0f, 9.4f)
                lineTo(21.0f, 17.6f)
                curveTo(21.0f, 18.9f, 19.9f, 20.0f, 18.6f, 20.0f)
                lineTo(5.4f, 20.0f)
                curveTo(4.1f, 20.0f, 3.0f, 18.9f, 3.0f, 17.6f)
                lineTo(3.0f, 9.4f)
                curveTo(3.0f, 8.1f, 4.1f, 7.0f, 5.4f, 7.0f)
                lineTo(7.9f, 7.0f)
                close()
                moveTo(12.0f, 9.7f)
                arcTo(3.8f, 3.8f, 0f, true, false, 12.01f, 9.7f)
                close()
            }
            fillPath {
                moveTo(12.0f, 11.5f)
                arcTo(2.0f, 2.0f, 0f, true, true, 11.99f, 11.5f)
                close()
            }
        }
    }

    /** Sleek pill-capsule microphone with U-cradle */
    val Mic: ImageVector by lazy {
        strokeIcon("Mic", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(12f, 3.6f)
                curveTo(13.85f, 3.6f, 15.2f, 4.95f, 15.2f, 6.8f)
                lineTo(15.2f, 11.8f)
                curveTo(15.2f, 13.65f, 13.85f, 15.0f, 12f, 15.0f)
                curveTo(10.15f, 15.0f, 8.8f, 13.65f, 8.8f, 11.8f)
                lineTo(8.8f, 6.8f)
                curveTo(8.8f, 4.95f, 10.15f, 3.6f, 12f, 3.6f)
                close()
            }
            strokePath(sw) {
                moveTo(5.8f, 11.5f)
                curveTo(5.8f, 15.0f, 8.55f, 17.8f, 12f, 17.8f)
                curveTo(15.45f, 17.8f, 18.2f, 15.0f, 18.2f, 11.5f)
            }
            strokePath(sw) {
                moveTo(12f, 17.8f)
                lineTo(12f, 20.6f)
            }
        }
    }

    /** Crisp paper-plane send icon */
    val Send: ImageVector by lazy {
        strokeIcon("Send", 1.85f) {
            fillPath {
                moveTo(3.6f, 4.65f)
                curveTo(3.22f, 4.48f, 2.82f, 4.86f, 2.98f, 5.26f)
                lineTo(5.45f, 11.2f)
                lineTo(13.2f, 12.0f)
                lineTo(5.45f, 12.8f)
                lineTo(2.98f, 18.74f)
                curveTo(2.82f, 19.14f, 3.22f, 19.52f, 3.6f, 19.35f)
                lineTo(20.65f, 12.55f)
                curveTo(21.12f, 12.36f, 21.12f, 11.64f, 20.65f, 11.45f)
                close()
            }
        }
    }

    /** Clean rounded Back arrow */
    val Back: ImageVector by lazy {
        strokeIcon("Back", 2.05f) { sw ->
            strokePath(sw) {
                moveTo(19.2f, 12f)
                lineTo(5.2f, 12f)
            }
            strokePath(sw) {
                moveTo(11.1f, 6.1f)
                lineTo(5.2f, 12f)
                lineTo(11.1f, 17.9f)
            }
        }
    }

    /** Perfectly balanced 3-dot vertical overflow */
    val MoreVert: ImageVector by lazy {
        strokeIcon("MoreVert") {
            fillPath {
                moveTo(12f, 5.2f)
                arcTo(1.55f, 1.55f, 0f, true, true, 11.99f, 5.2f)
                close()
                moveTo(12f, 10.45f)
                arcTo(1.55f, 1.55f, 0f, true, true, 11.99f, 10.45f)
                close()
                moveTo(12f, 15.7f)
                arcTo(1.55f, 1.55f, 0f, true, true, 11.99f, 15.7f)
                close()
            }
        }
    }

    /** Crisp 3-finder rounded QR code emblem matching top-left & username row */
    val QrCode: ImageVector by lazy {
        strokeIcon("QrCode", 1.85f) { sw ->
            // Top-left finder
            strokePath(sw) {
                moveTo(5.5f, 4.2f)
                lineTo(9.0f, 4.2f)
                curveTo(9.7f, 4.2f, 10.2f, 4.7f, 10.2f, 5.4f)
                lineTo(10.2f, 8.9f)
                curveTo(10.2f, 9.6f, 9.7f, 10.1f, 9.0f, 10.1f)
                lineTo(5.5f, 10.1f)
                curveTo(4.8f, 10.1f, 4.3f, 9.6f, 4.3f, 8.9f)
                lineTo(4.3f, 5.4f)
                curveTo(4.3f, 4.7f, 4.8f, 4.2f, 5.5f, 4.2f)
                close()
            }
            // Top-right finder
            strokePath(sw) {
                moveTo(15.0f, 4.2f)
                lineTo(18.5f, 4.2f)
                curveTo(19.2f, 4.2f, 19.7f, 4.7f, 19.7f, 5.4f)
                lineTo(19.7f, 8.9f)
                curveTo(19.7f, 9.6f, 19.2f, 10.1f, 18.5f, 10.1f)
                lineTo(15.0f, 10.1f)
                curveTo(14.3f, 10.1f, 13.8f, 9.6f, 13.8f, 8.9f)
                lineTo(13.8f, 5.4f)
                curveTo(13.8f, 4.7f, 14.3f, 4.2f, 15.0f, 4.2f)
                close()
            }
            // Bottom-left finder
            strokePath(sw) {
                moveTo(5.5f, 13.9f)
                lineTo(9.0f, 13.9f)
                curveTo(9.7f, 13.9f, 10.2f, 14.4f, 10.2f, 15.1f)
                lineTo(10.2f, 18.6f)
                curveTo(10.2f, 19.3f, 9.7f, 19.8f, 9.0f, 19.8f)
                lineTo(5.5f, 19.8f)
                curveTo(4.8f, 19.8f, 4.3f, 19.3f, 4.3f, 18.6f)
                lineTo(4.3f, 15.1f)
                curveTo(4.3f, 14.4f, 4.8f, 13.9f, 5.5f, 13.9f)
                close()
            }
            // Bottom-right geometric dot matrix
            fillPath {
                moveTo(14.9f, 13.7f)
                arcTo(1.1f, 1.1f, 0f, true, true, 14.89f, 13.7f)
                close()
                moveTo(18.8f, 13.7f)
                arcTo(1.1f, 1.1f, 0f, true, true, 18.79f, 13.7f)
                close()
                moveTo(16.85f, 15.85f)
                arcTo(1.1f, 1.1f, 0f, true, true, 16.84f, 15.85f)
                close()
                moveTo(14.9f, 18.0f)
                arcTo(1.1f, 1.1f, 0f, true, true, 14.89f, 18.0f)
                close()
                moveTo(18.8f, 18.0f)
                arcTo(1.1f, 1.1f, 0f, true, true, 18.79f, 18.0f)
                close()
            }
        }
    }

    /** Curved reply arrow */
    val Reply: ImageVector by lazy {
        strokeIcon("Reply", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(9.4f, 6.2f)
                lineTo(4.2f, 11.2f)
                lineTo(9.4f, 16.2f)
            }
            strokePath(sw) {
                moveTo(4.6f, 11.2f)
                lineTo(13.6f, 11.2f)
                curveTo(17.1f, 11.2f, 19.8f, 13.7f, 19.8f, 17.4f)
                lineTo(19.8f, 18.4f)
            }
        }
    }

    /** Crisp overlapping rounded sheets copy icon */
    val Copy: ImageVector by lazy {
        strokeIcon("Copy", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(9.5f, 8.5f)
                lineTo(17.5f, 8.5f)
                curveTo(18.6f, 8.5f, 19.5f, 9.4f, 19.5f, 10.5f)
                lineTo(19.5f, 18.5f)
                curveTo(19.5f, 19.6f, 18.6f, 20.5f, 17.5f, 20.5f)
                lineTo(9.5f, 20.5f)
                curveTo(8.4f, 20.5f, 7.5f, 19.6f, 7.5f, 18.5f)
                lineTo(7.5f, 10.5f)
                curveTo(7.5f, 9.4f, 8.4f, 8.5f, 9.5f, 8.5f)
                close()
            }
            strokePath(sw) {
                moveTo(15.5f, 8.5f)
                lineTo(15.5f, 6.0f)
                curveTo(15.5f, 4.9f, 14.6f, 4.0f, 13.5f, 4.0f)
                lineTo(6.5f, 4.0f)
                curveTo(5.4f, 4.0f, 4.5f, 4.9f, 4.5f, 6.0f)
                lineTo(4.5f, 14.0f)
                curveTo(4.5f, 15.1f, 5.4f, 16.0f, 6.5f, 16.0f)
                lineTo(7.5f, 16.0f)
            }
        }
    }

    /** Curved forward arrow */
    val Forward: ImageVector by lazy {
        strokeIcon("Forward", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(14.6f, 6.2f)
                lineTo(19.8f, 11.2f)
                lineTo(14.6f, 16.2f)
            }
            strokePath(sw) {
                moveTo(19.4f, 11.2f)
                lineTo(10.4f, 11.2f)
                curveTo(6.9f, 11.2f, 4.2f, 13.7f, 4.2f, 17.4f)
                lineTo(4.2f, 18.4f)
            }
        }
    }

    /** Precision tilted pin icon */
    val Pin: ImageVector by lazy {
        strokeIcon("Pin", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(14.8f, 4.2f)
                lineTo(19.8f, 9.2f)
                lineTo(17.9f, 11.1f)
                lineTo(15.2f, 10.6f)
                lineTo(12.4f, 13.4f)
                lineTo(13.2f, 16.3f)
                lineTo(11.6f, 17.9f)
                lineTo(6.1f, 12.4f)
                lineTo(7.7f, 10.8f)
                lineTo(10.6f, 11.6f)
                lineTo(13.4f, 8.8f)
                lineTo(12.9f, 6.1f)
                close()
            }
            strokePath(sw) {
                moveTo(8.9f, 15.1f)
                lineTo(4.3f, 19.7f)
            }
        }
    }

    /** Clean diagonal pencil edit icon */
    val Edit: ImageVector by lazy {
        strokeIcon("Edit", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(15.2f, 4.6f)
                lineTo(19.4f, 8.8f)
                lineTo(9.2f, 19.0f)
                lineTo(4.5f, 19.5f)
                lineTo(5.0f, 14.8f)
                close()
            }
            strokePath(sw) {
                moveTo(13.1f, 6.7f)
                lineTo(17.3f, 10.9f)
            }
        }
    }

    /** Refined rounded trash delete icon */
    val Delete: ImageVector by lazy {
        strokeIcon("Delete", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(4.5f, 6.5f)
                lineTo(19.5f, 6.5f)
            }
            strokePath(sw) {
                moveTo(9.2f, 6.5f)
                lineTo(9.6f, 4.4f)
                curveTo(9.75f, 3.85f, 10.25f, 3.5f, 10.8f, 3.5f)
                lineTo(13.2f, 3.5f)
                curveTo(13.75f, 3.5f, 14.25f, 3.85f, 14.4f, 4.4f)
                lineTo(14.8f, 6.5f)
            }
            strokePath(sw) {
                moveTo(6.5f, 6.5f)
                lineTo(7.4f, 18.2f)
                curveTo(7.5f, 19.5f, 8.55f, 20.5f, 9.85f, 20.5f)
                lineTo(14.15f, 20.5f)
                curveTo(15.45f, 20.5f, 16.5f, 19.5f, 16.6f, 18.2f)
                lineTo(17.5f, 6.5f)
            }
            strokePath(sw) {
                moveTo(10.2f, 10.6f)
                lineTo(10.5f, 16.5f)
                moveTo(13.8f, 10.6f)
                lineTo(13.5f, 16.5f)
            }
        }
    }

    /** Minimalist photo gallery frame */
    val Gallery: ImageVector by lazy {
        strokeIcon("Gallery", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(6.2f, 4.2f)
                lineTo(17.8f, 4.2f)
                curveTo(19.1f, 4.2f, 20.0f, 5.1f, 20.0f, 6.4f)
                lineTo(20.0f, 17.6f)
                curveTo(20.0f, 18.9f, 19.1f, 19.8f, 17.8f, 19.8f)
                lineTo(6.2f, 19.8f)
                curveTo(4.9f, 19.8f, 4.0f, 18.9f, 4.0f, 17.6f)
                lineTo(4.0f, 6.4f)
                curveTo(4.0f, 5.1f, 4.9f, 4.2f, 6.2f, 4.2f)
                close()
            }
            strokePath(sw) {
                moveTo(4.4f, 16.4f)
                lineTo(9.1f, 11.9f)
                curveTo(9.7f, 11.3f, 10.6f, 11.3f, 11.2f, 11.9f)
                lineTo(14.1f, 14.8f)
                lineTo(15.8f, 13.2f)
                curveTo(16.4f, 12.6f, 17.3f, 12.6f, 17.9f, 13.2f)
                lineTo(19.8f, 15.1f)
            }
            fillPath {
                moveTo(9.0f, 7.6f)
                arcTo(1.25f, 1.25f, 0f, true, true, 8.99f, 7.6f)
                close()
            }
        }
    }

    /** Crisp folded document file icon */
    val FileDoc: ImageVector by lazy {
        strokeIcon("FileDoc", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(7.2f, 3.6f)
                lineTo(13.8f, 3.6f)
                lineTo(18.8f, 8.6f)
                lineTo(18.8f, 18.2f)
                curveTo(18.8f, 19.4f, 17.8f, 20.4f, 16.6f, 20.4f)
                lineTo(7.2f, 20.4f)
                curveTo(6.0f, 20.4f, 5.2f, 19.4f, 5.2f, 18.2f)
                lineTo(5.2f, 5.8f)
                curveTo(5.2f, 4.6f, 6.0f, 3.6f, 7.2f, 3.6f)
                close()
            }
            strokePath(sw) {
                moveTo(13.6f, 3.8f)
                lineTo(13.6f, 8.8f)
                lineTo(18.6f, 8.8f)
            }
            strokePath(sw) {
                moveTo(8.5f, 13.2f)
                lineTo(15.2f, 13.2f)
                moveTo(8.5f, 16.5f)
                lineTo(13.0f, 16.5f)
            }
        }
    }

    /** Geometric location pin */
    val Location: ImageVector by lazy {
        strokeIcon("Location", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(12f, 20.6f)
                curveTo(12f, 20.6f, 18.4f, 14.9f, 18.4f, 10.0f)
                curveTo(18.4f, 6.45f, 15.55f, 3.6f, 12f, 3.6f)
                curveTo(8.45f, 3.6f, 5.6f, 6.45f, 5.6f, 10.0f)
                curveTo(5.6f, 14.9f, 12f, 20.6f, 12f, 20.6f)
                close()
            }
            strokePath(sw) {
                moveTo(12f, 7.6f)
                arcTo(2.4f, 2.4f, 0f, true, true, 11.99f, 7.6f)
                close()
            }
        }
    }

    /** Crisp chart / poll bars inside rounded frame */
    val Poll: ImageVector by lazy {
        strokeIcon("Poll", 1.9f) { sw ->
            strokePath(sw) {
                moveTo(5.2f, 7.2f)
                lineTo(14.5f, 7.2f)
                moveTo(5.2f, 12.0f)
                lineTo(18.8f, 12.0f)
                moveTo(5.2f, 16.8f)
                lineTo(11.4f, 16.8f)
            }
            fillPath {
                moveTo(17.5f, 6.1f)
                arcTo(1.1f, 1.1f, 0f, true, true, 17.49f, 6.1f)
                close()
            }
        }
    }

    /** Add contact person + plus icon */
    val PersonAdd: ImageVector by lazy {
        strokeIcon("PersonAdd", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(9.8f, 5.0f)
                arcTo(3.4f, 3.4f, 0f, true, true, 9.79f, 5.0f)
                close()
            }
            strokePath(sw) {
                moveTo(3.6f, 19.2f)
                curveTo(3.9f, 15.9f, 6.5f, 14.2f, 9.8f, 14.2f)
                curveTo(13.1f, 14.2f, 15.7f, 15.9f, 16.0f, 19.2f)
            }
            strokePath(sw) {
                moveTo(18.6f, 8.2f)
                lineTo(18.6f, 13.6f)
                moveTo(15.9f, 10.9f)
                lineTo(21.3f, 10.9f)
            }
        }
    }

    /** Clean contact person icon */
    val Contact: ImageVector by lazy {
        strokeIcon("Contact", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(12f, 4.8f)
                arcTo(3.6f, 3.6f, 0f, true, true, 11.99f, 4.8f)
                close()
            }
            strokePath(sw) {
                moveTo(5.0f, 19.4f)
                curveTo(5.4f, 15.8f, 8.2f, 14.0f, 12f, 14.0f)
                curveTo(15.8f, 14.0f, 18.6f, 15.8f, 19.0f, 19.4f)
            }
        }
    }

    /** Crisp Telegram-style speech bubble chat icon */
    val ChatBubble: ImageVector by lazy {
        strokeIcon("ChatBubble", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(6.6f, 4.4f)
                lineTo(17.4f, 4.4f)
                curveTo(19.35f, 4.4f, 20.6f, 5.65f, 20.6f, 7.6f)
                lineTo(20.6f, 14.4f)
                curveTo(20.6f, 16.35f, 19.35f, 17.6f, 17.4f, 17.6f)
                lineTo(9.4f, 17.6f)
                lineTo(5.1f, 20.2f)
                curveTo(4.65f, 20.45f, 4.15f, 20.1f, 4.25f, 19.6f)
                lineTo(4.9f, 16.6f)
                curveTo(3.95f, 15.95f, 3.4f, 15.2f, 3.4f, 14.4f)
                lineTo(3.4f, 7.6f)
                curveTo(3.4f, 5.65f, 4.65f, 4.4f, 6.6f, 4.4f)
                close()
            }
            strokePath(1.65f) {
                moveTo(7.8f, 9.5f)
                lineTo(16.2f, 9.5f)
            }
            strokePath(1.65f) {
                moveTo(7.8f, 13.0f)
                lineTo(13.2f, 13.0f)
            }
        }
    }

    /** Filled Telegram-style speech bubble for active tab and action tiles */
    val ChatBubbleFilled: ImageVector by lazy {
        strokeIcon("ChatBubbleFilled") {
            fillPath {
                moveTo(6.6f, 4.2f)
                lineTo(17.4f, 4.2f)
                curveTo(19.45f, 4.2f, 20.8f, 5.55f, 20.8f, 7.6f)
                lineTo(20.8f, 14.4f)
                curveTo(20.8f, 16.45f, 19.45f, 17.8f, 17.4f, 17.8f)
                lineTo(9.35f, 17.8f)
                lineTo(4.85f, 20.45f)
                curveTo(4.35f, 20.72f, 3.85f, 20.32f, 3.98f, 19.78f)
                lineTo(4.7f, 16.75f)
                curveTo(3.75f, 16.12f, 3.2f, 15.32f, 3.2f, 14.4f)
                lineTo(3.2f, 7.6f)
                curveTo(3.2f, 5.55f, 4.55f, 4.2f, 6.6f, 4.2f)
                close()
            }
        }
    }

    /** Sleek rounded ID card icon for Digital ID */
    val DigitalId: ImageVector by lazy {
        strokeIcon("DigitalId", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(4.6f, 5.2f)
                lineTo(19.4f, 5.2f)
                curveTo(20.6f, 5.2f, 21.4f, 6.0f, 21.4f, 7.2f)
                lineTo(21.4f, 16.8f)
                curveTo(21.4f, 18.0f, 20.6f, 18.8f, 19.4f, 18.8f)
                lineTo(4.6f, 18.8f)
                curveTo(3.4f, 18.8f, 2.6f, 18.0f, 2.6f, 16.8f)
                lineTo(2.6f, 7.2f)
                curveTo(2.6f, 6.0f, 3.4f, 5.2f, 4.6f, 5.2f)
                close()
            }
            strokePath(1.65f) {
                moveTo(8.3f, 8.8f)
                arcTo(1.7f, 1.7f, 0f, true, true, 8.29f, 8.8f)
                close()
            }
            strokePath(1.65f) {
                moveTo(5.8f, 15.4f)
                curveTo(6.1f, 13.7f, 7.1f, 13.0f, 8.3f, 13.0f)
                curveTo(9.5f, 13.0f, 10.5f, 13.7f, 10.8f, 15.4f)
            }
            strokePath(1.65f) {
                moveTo(13.2f, 9.6f)
                lineTo(18.4f, 9.6f)
            }
            strokePath(1.65f) {
                moveTo(13.2f, 13.0f)
                lineTo(18.4f, 13.0f)
            }
            strokePath(1.65f) {
                moveTo(13.2f, 15.6f)
                lineTo(16.4f, 15.6f)
            }
        }
    }

    /** Downward chevron for expandable reaction trays */
    val ExpandMore: ImageVector by lazy {
        strokeIcon("ExpandMore", 2.0f) { sw ->
            strokePath(sw) {
                moveTo(6.4f, 9.2f)
                lineTo(12.0f, 14.8f)
                lineTo(17.6f, 9.2f)
            }
        }
    }

    /** Refined notification bell */
    val Bell: ImageVector by lazy {
        strokeIcon("Bell", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(6.2f, 14.6f)
                lineTo(6.2f, 10.2f)
                curveTo(6.2f, 7.0f, 8.8f, 4.4f, 12f, 4.4f)
                curveTo(15.2f, 4.4f, 17.8f, 7.0f, 17.8f, 10.2f)
                lineTo(17.8f, 14.6f)
                lineTo(19.6f, 17.2f)
                lineTo(4.4f, 17.2f)
                close()
            }
            strokePath(sw) {
                moveTo(9.8f, 17.6f)
                curveTo(10.1f, 19.1f, 11.0f, 19.9f, 12f, 19.9f)
                curveTo(13.0f, 19.9f, 13.9f, 19.1f, 14.2f, 17.6f)
            }
        }
    }

    /** Muted bell with clean diagonal slash */
    val BellOff: ImageVector by lazy {
        strokeIcon("BellOff", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(8.2f, 5.8f)
                curveTo(9.2f, 4.9f, 10.55f, 4.4f, 12f, 4.4f)
                curveTo(15.2f, 4.4f, 17.8f, 7.0f, 17.8f, 10.2f)
                lineTo(17.8f, 14.0f)
                moveTo(6.2f, 10.6f)
                lineTo(6.2f, 14.6f)
                lineTo(4.4f, 17.2f)
                lineTo(16.0f, 17.2f)
                moveTo(9.8f, 17.6f)
                curveTo(10.1f, 19.1f, 11.0f, 19.9f, 12f, 19.9f)
                curveTo(13.0f, 19.9f, 13.9f, 19.1f, 14.2f, 17.6f)
            }
            strokePath(sw) {
                moveTo(4.0f, 4.0f)
                lineTo(20.0f, 20.0f)
            }
        }
    }

    /** Clean circle-slash block icon */
    val Block: ImageVector by lazy {
        strokeIcon("Block", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(12f, 3.8f)
                arcTo(8.2f, 8.2f, 0f, true, true, 11.99f, 3.8f)
                close()
            }
            strokePath(sw) {
                moveTo(6.2f, 6.2f)
                lineTo(17.8f, 17.8f)
            }
        }
    }

    /** Clean padlock security icon */
    val Lock: ImageVector by lazy {
        strokeIcon("Lock", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(6.6f, 10.5f)
                lineTo(17.4f, 10.5f)
                curveTo(18.5f, 10.5f, 19.4f, 11.4f, 19.4f, 12.5f)
                lineTo(19.4f, 18.2f)
                curveTo(19.4f, 19.3f, 18.5f, 20.2f, 17.4f, 20.2f)
                lineTo(6.6f, 20.2f)
                curveTo(5.5f, 20.2f, 4.6f, 19.3f, 4.6f, 18.2f)
                lineTo(4.6f, 12.5f)
                curveTo(4.6f, 11.4f, 5.5f, 10.5f, 6.6f, 10.5f)
                close()
            }
            strokePath(sw) {
                moveTo(8.2f, 10.5f)
                lineTo(8.2f, 7.6f)
                curveTo(8.2f, 5.5f, 9.9f, 3.8f, 12f, 3.8f)
                curveTo(14.1f, 3.8f, 15.8f, 5.5f, 15.8f, 7.6f)
                lineTo(15.8f, 10.5f)
            }
            fillPath {
                moveTo(12f, 14.1f)
                arcTo(1.25f, 1.25f, 0f, true, true, 11.99f, 14.1f)
                close()
            }
        }
    }

    /** Auto-delete timer clock icon matching Screenshot 2 */
    val AutoDelete: ImageVector by lazy {
        strokeIcon("AutoDelete", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(12f, 4.0f)
                curveTo(16.4f, 4.0f, 20.0f, 7.6f, 20.0f, 12.0f)
                curveTo(20.0f, 16.4f, 16.4f, 20.0f, 12.0f, 20.0f)
                curveTo(9.8f, 20.0f, 7.8f, 19.1f, 6.35f, 17.65f)
            }
            strokePath(sw) {
                moveTo(4.3f, 13.8f)
                curveTo(4.1f, 13.2f, 4.0f, 12.6f, 4.0f, 12.0f)
                moveTo(5.0f, 8.2f)
                curveTo(5.4f, 7.5f, 5.9f, 6.9f, 6.45f, 6.35f)
                moveTo(8.6f, 4.8f)
                curveTo(9.2f, 4.5f, 9.8f, 4.3f, 10.4f, 4.15f)
            }
            strokePath(sw) {
                moveTo(12f, 8.2f)
                lineTo(12f, 12.2f)
                lineTo(14.8f, 13.9f)
            }
        }
    }

    /** Warning exclamation inside circle for report/alert actions */
    val WarningCircle: ImageVector by lazy {
        strokeIcon("WarningCircle", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(12f, 3.8f)
                arcTo(8.2f, 8.2f, 0f, true, true, 11.99f, 3.8f)
                close()
            }
            strokePath(sw) {
                moveTo(12f, 8.2f)
                lineTo(12f, 12.8f)
            }
            fillPath {
                moveTo(12f, 15.35f)
                arcTo(1.1f, 1.1f, 0f, true, true, 11.99f, 15.35f)
                close()
            }
        }
    }

    /** Minimalist share arrow-out icon */
    val Share: ImageVector by lazy {
        strokeIcon("Share", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(12f, 14.5f)
                lineTo(12f, 4.2f)
            }
            strokePath(sw) {
                moveTo(8.2f, 8.0f)
                lineTo(12f, 4.2f)
                lineTo(15.8f, 8.0f)
            }
            strokePath(sw) {
                moveTo(5.5f, 12.5f)
                lineTo(5.5f, 17.6f)
                curveTo(5.5f, 18.9f, 6.5f, 19.9f, 7.8f, 19.9f)
                lineTo(16.2f, 19.9f)
                curveTo(17.5f, 19.9f, 18.5f, 18.9f, 18.5f, 17.6f)
                lineTo(18.5f, 12.5f)
            }
        }
    }

    /** Precision settings gear */
    val Settings: ImageVector by lazy {
        strokeIcon("Settings", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(12f, 8.8f)
                arcTo(3.2f, 3.2f, 0f, true, true, 11.99f, 8.8f)
                close()
            }
            strokePath(sw) {
                moveTo(19.4f, 13.4f)
                curveTo(19.55f, 12.48f, 19.55f, 11.52f, 19.4f, 10.6f)
                lineTo(21.1f, 9.2f)
                lineTo(19.3f, 6.1f)
                lineTo(17.2f, 6.9f)
                curveTo(16.48f, 6.32f, 15.66f, 5.84f, 14.76f, 5.5f)
                lineTo(14.4f, 3.3f)
                lineTo(10.8f, 3.3f)
                lineTo(10.44f, 5.5f)
                curveTo(9.54f, 5.84f, 8.72f, 6.32f, 8.0f, 6.9f)
                lineTo(5.9f, 6.1f)
                lineTo(4.1f, 9.2f)
                lineTo(5.8f, 10.6f)
                curveTo(5.65f, 11.52f, 5.65f, 12.48f, 5.8f, 13.4f)
                lineTo(4.1f, 14.8f)
                lineTo(5.9f, 17.9f)
                lineTo(8.0f, 17.1f)
                curveTo(8.72f, 17.68f, 9.54f, 18.16f, 10.44f, 18.5f)
                lineTo(10.8f, 20.7f)
                lineTo(14.4f, 20.7f)
                lineTo(14.76f, 18.5f)
                curveTo(15.66f, 18.16f, 16.48f, 17.68f, 17.2f, 17.1f)
                lineTo(19.3f, 17.9f)
                lineTo(21.1f, 14.8f)
                close()
            }
        }
    }

    /** Dual-person Contacts tab icon */
    val ContactsGroup: ImageVector by lazy {
        strokeIcon("ContactsGroup", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(9.2f, 5.4f)
                arcTo(3.1f, 3.1f, 0f, true, true, 9.19f, 5.4f)
                close()
            }
            strokePath(sw) {
                moveTo(3.4f, 19.0f)
                curveTo(3.8f, 15.8f, 6.2f, 14.2f, 9.2f, 14.2f)
                curveTo(12.2f, 14.2f, 14.6f, 15.8f, 15.0f, 19.0f)
            }
            strokePath(sw) {
                moveTo(15.6f, 6.2f)
                curveTo(17.1f, 6.2f, 18.3f, 7.4f, 18.3f, 8.9f)
                curveTo(18.3f, 10.4f, 17.1f, 11.6f, 15.6f, 11.6f)
            }
            strokePath(sw) {
                moveTo(16.6f, 14.6f)
                curveTo(18.9f, 15.0f, 20.4f, 16.5f, 20.7f, 19.0f)
            }
        }
    }

    /** Ultra-crisp double checkmarks for read status */
    val DoubleCheck: ImageVector by lazy {
        strokeIcon("DoubleCheck", 1.9f) { sw ->
            strokePath(sw) {
                moveTo(2.8f, 12.6f)
                lineTo(6.8f, 16.6f)
                lineTo(14.8f, 7.8f)
            }
            strokePath(sw) {
                moveTo(8.8f, 12.6f)
                lineTo(12.4f, 16.6f)
                lineTo(20.6f, 7.8f)
            }
        }
    }

    /** Ultra-crisp single checkmark for sent status */
    val SingleCheck: ImageVector by lazy {
        strokeIcon("SingleCheck", 1.95f) { sw ->
            strokePath(sw) {
                moveTo(4.8f, 12.6f)
                lineTo(9.4f, 17.2f)
                lineTo(19.2f, 7.4f)
            }
        }
    }

    /** Clean rounded globe for global MAX search & language */
    val Globe: ImageVector by lazy {
        strokeIcon("Globe", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(12f, 3.8f)
                arcTo(8.2f, 8.2f, 0f, true, true, 11.99f, 3.8f)
                close()
            }
            strokePath(sw) {
                moveTo(4.1f, 12f)
                lineTo(19.9f, 12f)
                moveTo(12f, 3.8f)
                curveTo(14.3f, 6.2f, 15.5f, 9.0f, 15.5f, 12.0f)
                curveTo(15.5f, 15.0f, 14.3f, 17.8f, 12f, 20.2f)
                curveTo(9.7f, 17.8f, 8.5f, 15.0f, 8.5f, 12.0f)
                curveTo(8.5f, 9.0f, 9.7f, 6.2f, 12f, 3.8f)
            }
        }
    }

    /** Clean downward chevron / close helper */
    val ChevronDown: ImageVector by lazy {
        strokeIcon("ChevronDown", 2.0f) { sw ->
            strokePath(sw) {
                moveTo(6.2f, 9.2f)
                lineTo(12f, 15.0f)
                lineTo(17.8f, 9.2f)
            }
        }
    }

    /** Clean right chevron */
    val ChevronRight: ImageVector by lazy {
        strokeIcon("ChevronRight", 2.0f) { sw ->
            strokePath(sw) {
                moveTo(9.2f, 6.2f)
                lineTo(15.0f, 12f)
                lineTo(9.2f, 17.8f)
            }
        }
    }

    /** Clean close X */
    val Close: ImageVector by lazy {
        strokeIcon("Close", 2.0f) { sw ->
            strokePath(sw) {
                moveTo(6.2f, 6.2f)
                lineTo(17.8f, 17.8f)
                moveTo(17.8f, 6.2f)
                lineTo(6.2f, 17.8f)
            }
        }
    }

    /** Clean megaphone channel icon */
    val Channel: ImageVector by lazy {
        strokeIcon("Channel", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(4.2f, 10.0f)
                lineTo(10.5f, 10.0f)
                lineTo(18.6f, 5.4f)
                lineTo(18.6f, 18.6f)
                lineTo(10.5f, 14.0f)
                lineTo(4.2f, 14.0f)
                close()
            }
            strokePath(sw) {
                moveTo(7.4f, 14.0f)
                lineTo(8.6f, 19.0f)
            }
        }
    }

    /** Clean save-to-gallery download photo icon */
    val SaveGallery: ImageVector by lazy {
        strokeIcon("SaveGallery", 1.85f) { sw ->
            strokePath(sw) {
                moveTo(12f, 4.2f)
                lineTo(12f, 14.4f)
            }
            strokePath(sw) {
                moveTo(8.2f, 10.8f)
                lineTo(12f, 14.6f)
                lineTo(15.8f, 10.8f)
            }
            strokePath(sw) {
                moveTo(4.8f, 16.5f)
                lineTo(4.8f, 18.0f)
                curveTo(4.8f, 19.1f, 5.7f, 20.0f, 6.8f, 20.0f)
                lineTo(17.2f, 20.0f)
                curveTo(18.3f, 20.0f, 19.2f, 19.1f, 19.2f, 18.0f)
                lineTo(19.2f, 16.5f)
            }
        }
    }
}
