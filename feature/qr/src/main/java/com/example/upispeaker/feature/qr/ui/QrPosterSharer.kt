package com.example.upispeaker.feature.qr.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.example.upispeaker.feature.qr.QrCardTheme
import com.example.upispeaker.feature.qr.QrCodeGenerator
import com.example.upispeaker.feature.qr.UpiQrPayload
import com.example.upispeaker.feature.qr.data.QrProfileEntity
import com.example.upispeaker.feature.qr.qrMatrixInkArgb
import java.io.File
import java.util.Locale

/**
 * Renders a snapshot of the standee card - themed header, framed QR, payee name, UPI ID and
 * the requested amount - and shares it as a single PNG through `Intent.ACTION_SEND`.
 *
 * The image is the payload: everything the receiver needs is visible on it. A short caption
 * is still attached for share targets that accept text only.
 */
object QrPosterSharer {

    /** Which view the snapshot should mirror. */
    enum class Style {
        /** The carousel standee card: themed header, framed QR, identity. */
        STANDEE,

        /** The full-screen payment preview: big QR, name, UPI ID, amount. */
        PAYMENT_QR
    }

    private const val WIDTH = 1080
    private const val HEIGHT = 1560
    private const val CARD_MARGIN = 60f
    private const val CARD_RADIUS = 44f
    private const val HEADER_HEIGHT = 120f
    private const val QR_SIZE = 600
    private const val FRAME_SIZE = 700f

    private val Paper = Color.parseColor("#F4F3EF")
    private val CardPaper = Color.WHITE
    private val Hairline = Color.parseColor("#E6E4DE")
    private val Ink = Color.parseColor("#111312")
    private val SecondaryInk = Color.parseColor("#575B58")
    private val MutedInk = Color.parseColor("#8C908D")

    fun share(
        context: Context,
        profile: QrProfileEntity,
        amount: String? = null,
        style: Style = Style.STANDEE
    ) {
        val file = writePoster(context, profile, amount, style)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val cleanAmount = amount?.trim()?.takeIf { it.isNotEmpty() }

        // Fallback caption only: the snapshot already shows every detail.
        val caption = buildString {
            append(profile.payeeName)
            append("\nUPI ID: ")
            append(profile.upiId)
            if (cleanAmount != null) {
                append("\nAmount: ₹")
                append(cleanAmount)
            }
        }

        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            putExtra(Intent.EXTRA_TITLE, profile.payeeName)
            // The URI must be in the ClipData for the read grant to reach the target app.
            clipData = ClipData.newRawUri("UPI QR", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share QR standee"))
    }

    fun writePoster(
        context: Context,
        profile: QrProfileEntity,
        amount: String? = null,
        style: Style = Style.STANDEE
    ): File {
        val bitmap = renderPoster(profile, amount, style)
        val dir = File(context.cacheDir, "qr_posters").apply { mkdirs() }
        val file = File(dir, "upi_qr_${profile.id}_${System.currentTimeMillis()}.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }

    /** The snapshot itself: one self-contained image of the chosen view. */
    fun renderPoster(
        profile: QrProfileEntity,
        amount: String? = null,
        style: Style = Style.STANDEE
    ): Bitmap = when (style) {
        Style.STANDEE -> renderStandee(profile, amount)
        Style.PAYMENT_QR -> renderPaymentQr(profile, amount)
    }

    /** Mirrors the carousel standee card. */
    private fun renderStandee(profile: QrProfileEntity, amount: String? = null): Bitmap {
        val theme = QrCardTheme.fromKey(profile.themeKey)
        val ink = qrMatrixInkArgb(profile.themeKey, profile.useBlackQrMatrix)
        val cleanAmount = amount?.trim()?.takeIf { it.isNotEmpty() }
        val payload = UpiQrPayload.build(profile.upiId, profile.payeeName, cleanAmount)

        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Paper)

        val card = RectF(CARD_MARGIN, CARD_MARGIN, WIDTH - CARD_MARGIN, HEIGHT - CARD_MARGIN)
        val cardPath = Path().apply {
            addRoundRect(card, CARD_RADIUS, CARD_RADIUS, Path.Direction.CW)
        }
        canvas.drawPath(cardPath, fill(CardPaper))
        canvas.drawPath(
            cardPath,
            fill(Hairline).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
        )

        drawHeader(canvas, card, profile, theme)
        val frame = drawQrFrame(canvas, card, payload, theme, ink)
        drawIdentity(canvas, card, frame, profile, theme, cleanAmount)
        drawFooter(canvas, card)

        return bitmap
    }

    /**
     * Mirrors the full-screen payment preview - payee, UPI ID, the large QR, the requested
     * amount and the scan hint - so what is shared is exactly what the user is looking at.
     */
    private fun renderPaymentQr(profile: QrProfileEntity, amount: String?): Bitmap {
        val theme = QrCardTheme.fromKey(profile.themeKey)
        val cleanAmount = amount?.trim()?.takeIf { it.isNotEmpty() }
        val payload = UpiQrPayload.build(profile.upiId, profile.payeeName, cleanAmount)

        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Ink
            textSize = 64f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        fit(namePaint, profile.payeeName, WIDTH - 160f)
        canvas.drawText(profile.payeeName, WIDTH / 2f, 240f, namePaint)

        val upiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SecondaryInk
            textSize = 36f
            textAlign = Paint.Align.CENTER
        }
        fit(upiPaint, profile.upiId, WIDTH - 160f)
        canvas.drawText(profile.upiId, WIDTH / 2f, 304f, upiPaint)

        val qrSize = 760
        val qr = QrCodeGenerator.generate(
            payload,
            qrSize,
            inkColor = qrMatrixInkArgb(profile.themeKey, profile.useBlackQrMatrix)
        )
        val qrTop = 380f
        canvas.drawBitmap(qr, (WIDTH - qrSize) / 2f, qrTop, null)

        var y = qrTop + qrSize + 120f
        if (cleanAmount != null) {
            canvas.drawText(
                "₹$cleanAmount",
                WIDTH / 2f,
                y,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = theme.headerArgb
                    textSize = 84f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
            )
            y += 92f
        }
        canvas.drawText(
            "Scan & Pay with any UPI app",
            WIDTH / 2f,
            y + 10f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = MutedInk
                textSize = 32f
                textAlign = Paint.Align.CENTER
            }
        )
        return bitmap
    }

    private fun drawHeader(
        canvas: Canvas,
        card: RectF,
        profile: QrProfileEntity,
        theme: QrCardTheme
    ) {
        val header = RectF(card.left, card.top, card.right, card.top + HEADER_HEIGHT)
        val headerPath = Path().apply {
            addRoundRect(
                header,
                floatArrayOf(
                    CARD_RADIUS, CARD_RADIUS,
                    CARD_RADIUS, CARD_RADIUS,
                    0f, 0f,
                    0f, 0f
                ),
                Path.Direction.CW
            )
        }
        canvas.drawPath(headerPath, fill(theme.headerArgb))

        val baseline = card.top + HEADER_HEIGHT / 2f + 11f
        canvas.drawCircle(card.left + 38f, card.top + HEADER_HEIGHT / 2f, 6f, fill(Color.WHITE))

        val headerText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(
            profile.label.uppercase(Locale.ROOT),
            card.left + 62f,
            baseline,
            headerText.apply { textAlign = Paint.Align.LEFT }
        )
        canvas.drawText(
            "UPI",
            card.right - 52f,
            baseline,
            headerText.apply { textAlign = Paint.Align.RIGHT }
        )
    }

    /** Draws the framed QR and returns the frame bounds so the text can flow under it. */
    private fun drawQrFrame(
        canvas: Canvas,
        card: RectF,
        payload: String,
        theme: QrCardTheme,
        ink: Int
    ): RectF {
        val frameLeft = (WIDTH - FRAME_SIZE) / 2f
        val frameTop = card.top + HEADER_HEIGHT + 60f
        val frame = RectF(frameLeft, frameTop, frameLeft + FRAME_SIZE, frameTop + FRAME_SIZE)
        val framePath = Path().apply {
            addRoundRect(frame, 28f, 28f, Path.Direction.CW)
        }
        canvas.drawPath(framePath, fill(CardPaper))
        canvas.drawPath(
            framePath,
            fill(Hairline).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
            }
        )

        val qr = QrCodeGenerator.generate(payload, QR_SIZE, inkColor = ink)
        val qrLeft = (WIDTH - QR_SIZE) / 2f
        val qrTop = frameTop + (FRAME_SIZE - QR_SIZE) / 2f
        canvas.drawBitmap(qr, qrLeft, qrTop, null)

        // Center monogram: safe because the payload uses error correction H.
        val badge = RectF(
            WIDTH / 2f - 75f,
            qrTop + QR_SIZE / 2f - 42f,
            WIDTH / 2f + 75f,
            qrTop + QR_SIZE / 2f + 42f
        )
        canvas.drawRoundRect(badge, 16f, 16f, fill(CardPaper))
        canvas.drawText(
            "UPI",
            WIDTH / 2f,
            badge.centerY() + 10f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.headerArgb
                textSize = 30f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
        )
        return frame
    }

    private fun drawIdentity(
        canvas: Canvas,
        card: RectF,
        frame: RectF,
        profile: QrProfileEntity,
        theme: QrCardTheme,
        amount: String?
    ) {
        var y = frame.bottom + 92f
        val maxWidth = card.width() - 120f

        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Ink
            textSize = 46f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        fit(namePaint, profile.payeeName, maxWidth)
        canvas.drawText(profile.payeeName, WIDTH / 2f, y, namePaint)

        y += 60f
        val upiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SecondaryInk
            textSize = 34f
            textAlign = Paint.Align.CENTER
        }
        fit(upiPaint, profile.upiId, maxWidth)
        canvas.drawText(profile.upiId, WIDTH / 2f, y, upiPaint)

        if (amount != null) {
            y += 58f
            val amountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.headerArgb
                textSize = 60f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val label = "₹$amount"
            val pillWidth = amountPaint.measureText(label) + 110f
            val pill = RectF(
                WIDTH / 2f - pillWidth / 2f,
                y - 52f,
                WIDTH / 2f + pillWidth / 2f,
                y + 24f
            )
            canvas.drawRoundRect(
                pill,
                22f,
                22f,
                fill(
                    Color.argb(
                        26,
                        Color.red(theme.headerArgb),
                        Color.green(theme.headerArgb),
                        Color.blue(theme.headerArgb)
                    )
                )
            )
            canvas.drawText(label, WIDTH / 2f, y, amountPaint)
        }
    }

    private fun drawFooter(canvas: Canvas, card: RectF) {
        canvas.drawText(
            "Scan & Pay with any UPI app",
            WIDTH / 2f,
            card.bottom - 92f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = MutedInk
                textSize = 28f
                textAlign = Paint.Align.CENTER
            }
        )
        canvas.drawText(
            "UPI SPEAKER",
            WIDTH / 2f,
            card.bottom - 44f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Ink
                textSize = 26f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
        )
    }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    /** Shrinks the text until it fits, so a long UPI ID never bleeds out of the card. */
    private fun fit(paint: Paint, text: String, maxWidth: Float) {
        var size = paint.textSize
        while (size > 22f && paint.measureText(text) > maxWidth) {
            size -= 2f
            paint.textSize = size
        }
    }
}
