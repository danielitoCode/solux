package com.danielitocode.facturador.infrastructure.pdf

import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.danielitocode.facturador.features.reservations.domain.entities.CloseoutPreview
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerProvidedMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.JobLaborLine
import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterialLine
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class InvoicePdfGenerator {
    fun existingFile(filesDir: File, reservationId: String, userId: String): File =
        File(File(File(filesDir, "invoices"), safeName(userId)), "Factura_SOLUX_${safeName(reservationId)}.pdf")

    fun generate(
        filesDir: File,
        reservation: Reservation,
        preview: CloseoutPreview,
        userId: String,
        branding: InvoiceBranding = InvoiceBranding()
    ): File {
        val closeout = requireNotNull(preview.closeout) { "El trabajo todavía no tiene cierre confirmado." }
        require(!closeout.materialsConfirmedAt.isNullOrBlank()) {
            "No existe snapshot confirmado de consumo. No se puede emitir factura."
        }
        val exchangeRate = requireNotNull(closeout.exchangeRate) {
            "Cierre antiguo sin snapshot USD/CUP; no se puede reconstruir equivalencia histórica."
        }
        require(exchangeRate > 0.0 && closeout.exchangeRateAt != null &&
            closeout.exchangeRateSource == "DIRECTORIO_CUBANO"
        ) { "Snapshot cambiario inválido." }

        val output = existingFile(filesDir, reservation.id, userId)
        output.parentFile?.mkdirs()
        val document = PdfDocument()
        try {
            val page = InvoicePage(document, branding, closeout)
            page.header(reservation, closeout.id, closeout.closedAt)
            page.section("Detalle de mano de obra registrada")
            page.laborTable(preview.labor.filter { it.status != "cancelled" })
            page.section("Detalle facturado")
            page.materialTable(preview.materials)
            page.materialSubtotal(closeout.materialsCharge, closeout.materialsChargeUsd)
            if (closeout.laborCharge > 0.0) {
                page.billRow("Mano de obra", "1", money(closeout.laborCharge), money(closeout.laborCharge))
            }
            if (closeout.otherCharge > 0.0) {
                page.billRow(
                    if (closeout.notes.isBlank()) "Cargos adicionales" else "Cargos adicionales · ${closeout.notes}",
                    "—",
                    "—",
                    money(closeout.otherCharge)
                )
            }
            page.section("Material aportado por cliente (sin coste Solux)")
            page.customerMaterials(preview.customerMaterials)
            page.total(closeout.totalCharge)
            page.footer()
            FileOutputStream(output).use { document.writeTo(it) }
        } finally {
            document.close()
        }
        return output
    }


    /** PDF de cotización preliminar. No requiere cierre ni snapshot de consumo real. */
    fun generateQuotation(
        filesDir: File,
        reservation: Reservation,
        quotation: com.danielitocode.facturador.features.reservations.domain.entities.CustomerQuotation,
        userId: String,
        branding: InvoiceBranding = InvoiceBranding()
    ): File {
        val output = File(
            File(File(filesDir, "quotations"), safeName(userId)),
            "Cotizacion_SOLUX_${safeName(reservation.trackingCode)}.pdf"
        )
        output.parentFile?.mkdirs()
        val document = PdfDocument()
        val width = 595
        val height = 842
        val margin = 42f
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f; color = 0xFF172033.toInt() }
        val muted = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; color = 0xFF667085.toInt() }
        val bold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 11f
            color = 0xFF172033.toInt()
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 20f
            color = 0xFF172033.toInt()
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        val currency = NumberFormat.getCurrencyInstance(Locale("es", "US"))
        var pageNumber = 0
        var page: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var y = 52f
        fun newPage() {
            pageNumber++
            page = document.startPage(PdfDocument.PageInfo.Builder(width, height, pageNumber).create())
            canvas = page?.canvas
            y = 52f
        }
        fun finishPage() {
            page?.let(document::finishPage)
            page = null
            canvas = null
        }
        fun ensure(space: Float) {
            if (y + space <= 770f) return
            finishPage()
            newPage()
            canvas?.drawText("COTIZACIÓN PRELIMINAR · CONTINUACIÓN", margin, y, bold)
            y += 24f
        }
        fun wrapped(value: String, maxWidth: Float = 500f) {
            val c = canvas ?: return
            var line = ""
            value.split(Regex("\\s+")).forEach { word ->
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (body.measureText(candidate) <= maxWidth || line.isEmpty()) line = candidate
                else {
                    ensure(14f)
                    canvas?.drawText(line, margin, y, body)
                    y += 13f
                    line = word
                }
            }
            if (line.isNotEmpty()) {
                ensure(14f)
                canvas?.drawText(line, margin, y, body)
                y += 13f
            }
        }
        try {
            newPage()
            canvas?.drawText(branding.companyName, margin, y, title)
            canvas?.drawText("COTIZACIÓN PRELIMINAR", 360f, y, bold)
            y += 24f
            canvas?.drawText(branding.tagline.ifBlank { "SERVICIOS TÉCNICOS" }, margin, y, muted)
            y += 25f
            canvas?.drawText("Cliente: ${reservation.customerName}", margin, y, body); y += 15f
            canvas?.drawText("Referencia: ${reservation.trackingCode}", margin, y, body); y += 15f
            canvas?.drawText("Servicio: ${reservation.serviceCategory}", margin, y, body); y += 15f
            canvas?.drawText("Fecha: ${java.time.LocalDate.now()}", margin, y, body); y += 22f
            canvas?.drawText("Importe total previsto", margin, y, bold)
            val total = currency.format(quotation.total)
            canvas?.drawText(total, 553f - bold.measureText(total), y, bold)
            y += 15f
            val rate = quotation.exchangeRate ?: error("La cotización requiere una tasa USD/CUP vigente.")
            require(rate > java.math.BigDecimal.ZERO && quotation.exchangeRateAt != null && quotation.exchangeRateSource == "DIRECTORIO_CUBANO")
            wrapped("Equivalente informativo: CUP ${NumberFormat.getNumberInstance(Locale("es", "CU")).format(quotation.total.multiply(rate))}")
            wrapped("Tasa aplicada: ${rate.toPlainString()} CUP/USD · ${quotation.exchangeRateAt} · ${quotation.exchangeRateSource}")
            y += 8f
            if (quotation.includesBreakdown) {
                canvas?.drawText("DESGLOSE PREVISTO", margin, y, bold); y += 18f
                quotation.lines.forEach { line ->
                    ensure(36f)
                    wrapped(line.description)
                    val originalAmount = if (line.currency == "CUP") "CUP ${NumberFormat.getNumberInstance(Locale("es", "CU")).format(line.total)}" else currency.format(line.total)
                    val equivalent = if (line.currency == "CUP") " · ${currency.format(line.total.divide(rate, 2, java.math.RoundingMode.HALF_UP))}" else ""
                    val detail = "${line.quantity.stripTrailingZeros().toPlainString()} ${line.unit} × ${line.currency} ${line.unitPrice.toPlainString()}$equivalent"
                    canvas?.drawText(detail, margin + 8f, y, muted)
                    val amount = originalAmount
                    canvas?.drawText(amount, 553f - body.measureText(amount), y, body)
                    y += 17f
                    if (line.notes.isNotBlank()) { wrapped("Nota: ${line.notes}"); y += 3f }
                }
                ensure(20f)
                canvas?.drawText("Materiales previstos", margin, y, body)
                val materials = "CUP ${NumberFormat.getNumberInstance(Locale("es", "CU")).format(quotation.materialsTotalCup)}"
                canvas?.drawText(materials, 553f - body.measureText(materials), y, body)
                y += 15f
                val materialsUsd = currency.format(quotation.materialsTotalUsd)
                canvas?.drawText("Equivalente materiales: $materialsUsd", margin, y, muted)
                y += 17f
                canvas?.drawText("Mano de obra prevista", margin, y, body)
                val labor = currency.format(quotation.laborAmount)
                canvas?.drawText(labor, 553f - body.measureText(labor), y, body)
                y += 15f
                val laborCup = "CUP ${NumberFormat.getNumberInstance(Locale("es", "CU")).format(quotation.laborAmount.multiply(rate))}"
                canvas?.drawText("Equivalente mano de obra: $laborCup", margin, y, muted)
                y += 22f
            }
            ensure(90f)
            canvas?.drawText("CONDICIONES DE LA PREVISIÓN", margin, y, bold); y += 18f
            wrapped("Esta cotización es preliminar y no constituye precio definitivo ni factura.")
            wrapped("Cantidades, materiales, mano de obra y total pueden variar según demanda y consumo real, comportamiento de materiales, montaje, condiciones detectadas y exigencias técnicas del proceso.")
            wrapped("El importe final se determinará al cerrar el trabajo según alcance ejecutado, consumos reales confirmados y tasa USD/CUP vigente en la fecha de cierre. La tasa de esta previsión no se reutiliza para facturar.")
            wrapped("Se recomienda facturar en USD los factores cuyo precio de origen esté fijado en USD para evitar incidencias cambiarias.")
            y += 10f
            if (quotation.recipient.isNotBlank()) {
                wrapped("Destinatario: ${quotation.recipient}")
            }
            finishPage()
            FileOutputStream(output).use { document.writeTo(it) }
        } finally {
            page?.let(document::finishPage)
            document.close()
        }
        return output
    }

    private fun money(value: Double): String =
        NumberFormat.getCurrencyInstance(Locale("es", "US")).format(value)

    private fun safeName(value: String): String =
        value.replace(Regex("[^A-Za-z0-9_-]"), "_")

    private inner class InvoicePage(
        private val document: PdfDocument,
        private val branding: InvoiceBranding,
        private val closeout: com.danielitocode.facturador.features.reservations.domain.entities.JobCloseout
    ) {
        private val width = 595
        private val height = 842
        private val left = 42f
        private val right = 553f
        private val body = paint(10f, false)
        private val muted = paint(9f, false, 0xFF667085.toInt())
        private val bold = paint(10f, true)
        private val smallBold = paint(8f, true, 0xFF344054.toInt())
        private var pageNumber = 0
        private var page: PdfDocument.Page? = null
        private var canvas: Canvas? = null
        private var y = 48f

        init { newPage() }

        fun header(reservation: Reservation, closeoutId: String, closedAt: String) {
            val c = canvas ?: return
            val logo = branding.logoFile?.let { BitmapFactory.decodeFile(it.absolutePath) }
            if (logo != null) {
                val targetWidth = 112
                val ratio = targetWidth.toFloat() / logo.width.coerceAtLeast(1)
                val scaled = android.graphics.Bitmap.createScaledBitmap(
                    logo,
                    targetWidth,
                    (logo.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
                c.drawBitmap(scaled, left, y, null)
                if (scaled !== logo) scaled.recycle()
                logo.recycle()
            } else {
                c.drawText(branding.companyName, left, y + 22f, paint(25f, true))
            }
            c.drawText(branding.tagline.ifBlank { "SERVICIOS TÉCNICOS" }, left, y + 40f, muted)
            val issuerDetails = listOf(branding.email, branding.phone, branding.address)
                .filter(String::isNotBlank)
                .joinToString(" · ")
            if (issuerDetails.isNotBlank()) {
                drawWrapped(issuerDetails, left, y + 54f, 300f, muted, 10f)
            }
            val title = paint(19f, true)
            val titleText = "FACTURA FINAL"
            c.drawText(titleText, right - title.measureText(titleText), y + 20f, title)
            val subtitle = "Trabajo completado"
            c.drawText(subtitle, right - muted.measureText(subtitle), y + 38f, muted)
            y += 78f
            line()
            y += 18f

            val col1 = left
            val col2 = 222f
            val col3 = 392f
            val top = y
            val bottom1 = metaBlock(col1, "CLIENTE", listOf(reservation.customerName, reservation.customerEmail, reservation.customerPhone), 160f, top)
            val bottom2 = metaBlock(col2, "FACTURA / TRABAJO", listOf(closeoutId.take(8).uppercase(Locale.US), reservation.trackingCode, reservation.serviceCategory, reservation.address), 155f, top)
            val bottom3 = metaBlock(col3, "FECHA DE EMISIÓN", listOf(formatDate(closedAt), "Referencia:", reservation.id), 155f, top)
            y = maxOf(bottom1, bottom2, bottom3) + 10f
            ensure(30f)
            drawWrapped("Tasa de cierre: ${closeout.exchangeRate} CUP/USD · ${closeout.exchangeRateAt} · ${closeout.exchangeRateSource}", left, y + 10f, right - left, muted, 11f)
            y += 23f
        }

        private fun metaBlock(x: Float, label: String, values: List<String>, maxWidth: Float, top: Float): Float {
            val c = canvas ?: return top
            c.drawText(label, x, top, smallBold)
            var lineY = top + 15f
            values.filter { it.isNotBlank() }.forEach { value ->
                val lines = drawWrapped(value, x, lineY, maxWidth, body, 12f)
                lineY += maxOf(13f, lines * 12f)
            }
            return lineY
        }

        fun section(title: String) {
            ensure(34f)
            y += 10f
            (canvas ?: return).drawText(title.uppercase(Locale.US), left, y, smallBold)
            y += 12f
        }

        fun laborTable(lines: List<JobLaborLine>) {
            tableHeader(listOf("Concepto / función", "Horas", "Estado"), listOf(left, 430f, 490f))
            if (lines.isEmpty()) {
                ensure(24f)
                (canvas ?: return).drawText("Sin mano de obra desglosada", left, y + 12f, body)
                y += 22f
                return
            }
            lines.forEach { laborLine ->
                ensure(26f)
                val descriptionLines = drawWrapped(laborLine.roleDescription, left, y + 12f, 300f, body, 12f)
                val hours = NumberFormat.getNumberInstance(Locale.US).format(laborLine.hours)
                (canvas ?: return).drawText(hours, 460f - body.measureText(hours), y + 12f, body)
                val status = when (laborLine.status) {
                    "paid" -> "Pagada"
                    "partially_paid" -> "Pago parcial"
                    else -> "Devengada"
                }
                (canvas ?: return).drawText(status, 548f - body.measureText(status), y + 12f, body)
                y += maxOf(23f, descriptionLines * 12f + 10f)
                line()
            }
        }

        fun materialTable(lines: List<ReservationMaterialLine>) {
            tableHeader(listOf("Concepto", "Cantidad", "Precio unitario", "Importe"), listOf(left, 330f, 418f, 510f))
            if (lines.isEmpty()) {
                ensure(24f)
                (canvas ?: return).drawText("Sin consumibles de Solux registrados", left, y + 12f, body)
                y += 22f
                return
            }
            lines.forEach { item ->
                val description = if (item.notes.isBlank()) "Material: ${item.productName}" else "Material: ${item.productName} · ${item.notes}"
                val rate = requireNotNull(closeout.exchangeRate)
                val unitUsd = item.unitCost / rate
                val totalUsd = item.lineTotal / rate
                billRow(description, "${formatQty(item.quantity)} ${item.unit}", "CUP ${moneyNumber(item.unitCost)}", "CUP ${moneyNumber(item.lineTotal)}")
                ensure(18f)
                (canvas ?: return).drawText("Equivalente USD: ${money(totalUsd)} · unitario ${money(unitUsd)}", left + 8f, y + 10f, muted)
                y += 15f
            }
        }

        fun materialSubtotal(amountCup: Double, amountUsd: Double) {
            ensure(28f)
            val label = "Subtotal consumibles"
            val cup = "CUP ${moneyNumber(amountCup)}"
            (canvas ?: return).drawText(label, left + 8f, y + 12f, bold)
            (canvas ?: return).drawText(cup, 380f - body.measureText(cup), y + 12f, body)
            val usd = money(amountUsd)
            (canvas ?: return).drawText(usd, right - body.measureText(usd), y + 12f, bold)
            y += 22f
            line()
        }

        fun billRow(description: String, quantity: String, unitPrice: String, amount: String) {
            ensure(30f)
            val descriptionLines = drawWrapped(description, left, y + 12f, 235f, body, 12f)
            val qtyPaint = body
            (canvas ?: return).drawText(quantity, 378f - qtyPaint.measureText(quantity), y + 12f, qtyPaint)
            (canvas ?: return).drawText(unitPrice, 468f - qtyPaint.measureText(unitPrice), y + 12f, qtyPaint)
            (canvas ?: return).drawText(amount, right - qtyPaint.measureText(amount), y + 12f, bold)
            y += maxOf(23f, descriptionLines * 12f + 10f)
            line()
        }

        fun customerMaterials(lines: List<CustomerProvidedMaterial>) {
            if (lines.isEmpty()) {
                ensure(22f)
                (canvas ?: return).drawText("Sin aportes de cliente registrados.", left, y + 12f, muted)
                y += 20f
                return
            }
            lines.forEach { item ->
                ensure(26f)
                val description = if (item.notes.isBlank()) item.description else "${item.description} · ${item.notes}"
                val descriptionLines = drawWrapped(description, left, y + 12f, 350f, body, 12f)
                val qty = "${item.quantity.stripTrailingZeros().toPlainString()} ${item.unit}"
                (canvas ?: return).drawText(qty, right - body.measureText(qty), y + 12f, body)
                y += maxOf(23f, descriptionLines * 12f + 10f)
                line()
            }
        }

        fun total(value: Double) {
            ensure(62f)
            y += 10f
            val label = "TOTAL FACTURADO"
            val labelPaint = paint(12f, true)
            val amountPaint = paint(20f, true)
            (canvas ?: return).drawText(label, 350f, y + 16f, labelPaint)
            val amount = NumberFormat.getCurrencyInstance(Locale("es", "US")).format(value)
            (canvas ?: return).drawText(amount, right - amountPaint.measureText(amount), y + 18f, amountPaint)
            y += 22f
            val cupEquivalent = "Equivalente informativo: CUP ${moneyNumber(value * requireNotNull(closeout.exchangeRate))}"
            (canvas ?: return).drawText(cupEquivalent, left, y + 12f, muted)
            y += 20f
            line(2f)
        }

        fun footer() {
            ensure(56f)
            y += 18f
            (canvas ?: return).drawText("Estado de pago: Consultar Finanzas", left, y, bold)
            y += 14f
            drawWrapped(
                "Importes de consumibles expresados en CUP y equivalencia USD calculada con tasa congelada al cierre. Mano de obra y cargos adicionales facturados en USD. Esta factura acredita el cargo registrado, no el pago. Los pagos se registran en Finanzas.",
                left, y, right - left, muted, 12f
            )
            finishPage()
        }

        private fun tableHeader(labels: List<String>, positions: List<Float>) {
            ensure(26f)
            val c = canvas ?: return
            c.drawRect(left, y, right, y + 20f, paint(1f, false, 0xFFF2F4F7.toInt()))
            labels.forEachIndexed { index, label ->
                val x = positions[index]
                c.drawText(label.uppercase(Locale.US), x, y + 13f, smallBold)
            }
            y += 25f
        }

        private fun drawWrapped(text: String, x: Float, baseline: Float, maxWidth: Float, p: Paint, lineHeight: Float): Int {
            val c = canvas ?: return 0
            val words = text.split(Regex("\\s+")).filter(String::isNotBlank)
            var current = ""
            var lineCount = 0
            words.forEach { word ->
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (p.measureText(candidate) <= maxWidth || current.isEmpty()) {
                    current = candidate
                } else {
                    c.drawText(current, x, baseline + lineCount * lineHeight, p)
                    lineCount++
                    current = word
                }
            }
            if (current.isNotEmpty()) {
                c.drawText(current, x, baseline + lineCount * lineHeight, p)
                lineCount++
            }
            return lineCount
        }

        private fun ensure(space: Float) {
            if (y + space <= 780f) return
            finishPage()
            newPage()
            y = 50f
            (canvas ?: return).drawText("FACTURA FINAL · CONTINUACIÓN", left, y, smallBold)
            y += 18f
        }

        private fun line(stroke: Float = 0.7f) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFEAECF0.toInt()
                this.strokeWidth = stroke
            }
            (canvas ?: return).drawLine(left, y, right, y, p)
            y += 1f
        }

        private fun newPage() {
            pageNumber++
            val info = PdfDocument.PageInfo.Builder(width, height, pageNumber).create()
            page = document.startPage(info)
            canvas = page?.canvas
        }

        private fun finishPage() {
            page?.let(document::finishPage)
            page = null
            canvas = null
        }

        private fun paint(size: Float, isBold: Boolean, color: Int = 0xFF172033.toInt()) =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                textSize = size
                typeface = Typeface.create(
                    "sans-serif",
                    if (isBold) Typeface.BOLD else Typeface.NORMAL
                )
            }

        private fun formatDate(value: String): String = try {
            OffsetDateTime.parse(value).format(DateTimeFormatter.ofPattern("MM/dd/yyyy", Locale.US))
        } catch (_: Exception) {
            value.take(10)
        }

        private fun moneyNumber(value: Double): String =
            NumberFormat.getNumberInstance(Locale("es", "CU")).format(value)

        private fun formatQty(value: Double): String =
            NumberFormat.getNumberInstance(Locale.US).format(value)
    }
}
