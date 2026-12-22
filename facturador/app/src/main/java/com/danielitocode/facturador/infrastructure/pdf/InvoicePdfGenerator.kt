package com.danielitocode.facturador.infrastructure.pdf

import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.danielitocode.facturador.features.reservations.domain.entities.CloseoutPreview
import com.danielitocode.facturador.features.reservations.domain.entities.JobCloseout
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


    /** PDF de cotización preliminar con jerarquía visual y lenguaje orientado al cliente. */
    fun generateQuotation(
        filesDir: File,
        reservation: Reservation,
        quotation: com.danielitocode.facturador.features.reservations.domain.entities.CustomerQuotation,
        userId: String,
        branding: InvoiceBranding = InvoiceBranding()
    ): File {
        val rate = requireNotNull(quotation.exchangeRate?.takeIf { it > java.math.BigDecimal.ZERO }) {
            "La cotización requiere una tasa USD/CUP vigente."
        }
        require(!quotation.exchangeRateAt.isNullOrBlank() && quotation.exchangeRateSource == "DIRECTORIO_CUBANO") {
            "La cotización requiere fecha y fuente de tasa válidas."
        }
        val output = File(
            File(File(filesDir, "quotations"), safeName(userId)),
            "Cotizacion_SOLUX_${safeName(reservation.trackingCode)}.pdf"
        )
        output.parentFile?.mkdirs()
        val document = PdfDocument()
        val width = 595
        val height = 842
        val left = 42f
        val right = 553f
        val navy = 0xFF17324D.toInt()
        val green = 0xFF1C7F33.toInt()
        val gold = 0xFFF EBA13.toInt()
        val ink = 0xFF253447.toInt()
        val mutedColor = 0xFF667085.toInt()
        val lineColor = 0xFFE4E9EF.toInt()
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 9.5f
            color = ink
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        val muted = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 8f
            color = mutedColor
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 7.5f
            color = mutedColor
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = 0.06f
        }
        val semibold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 10f
            color = navy
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 21f
            color = navy
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        val sectionTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 10f
            color = navy
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        val amountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 17f
            color = navy
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        val currency = NumberFormat.getCurrencyInstance(Locale("es", "US"))
        var pageNumber = 0
        var page: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var y = 48f

        fun newPage() {
            pageNumber++
            page = document.startPage(PdfDocument.PageInfo.Builder(width, height, pageNumber).create())
            canvas = page?.canvas
            y = 48f
        }
        fun finishPage() {
            page?.let(document::finishPage)
            page = null
            canvas = null
        }
        fun rule(color: Int = lineColor, stroke: Float = 0.8f) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; strokeWidth = stroke }
            canvas?.drawLine(left, y, right, y, p)
            y += 1f
        }
        fun ensure(space: Float) {
            if (y + space <= 770f) return
            finishPage()
            newPage()
            canvas?.drawText("COTIZACIÓN PRELIMINAR · CONTINUACIÓN", left, y, sectionTitle)
            y += 22f
        }
        fun wrapped(value: String, x: Float = left, maxWidth: Float = right - left, paint: Paint = body, lineHeight: Float = 13f) {
            var current = ""
            value.trim().split(Regex("\\s+")).filter(String::isNotBlank).forEach { word ->
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth || current.isEmpty()) current = candidate
                else {
                    ensure(lineHeight + 2f)
                    canvas?.drawText(current, x, y, paint)
                    y += lineHeight
                    current = word
                }
            }
            if (current.isNotEmpty()) {
                ensure(lineHeight + 2f)
                canvas?.drawText(current, x, y, paint)
                y += lineHeight
            }
        }
        fun section(text: String) {
            ensure(34f)
            y += 8f
            canvas?.drawRoundRect(left, y - 11f, left + 4f, y + 3f, 2f, 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = green })
            canvas?.drawText(text.uppercase(Locale("es", "ES")), left + 12f, y, sectionTitle)
            y += 12f
        }
        fun meta(labelText: String, value: String, x: Float, top: Float, widthValue: Float) {
            val c = canvas ?: return
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF6F8FA.toInt() }
            c.drawRoundRect(x, top, x + widthValue, top + 48f, 7f, 7f, bg)
            c.drawText(labelText.uppercase(Locale("es", "ES")), x + 10f, top + 15f, label)
            var text = value
            while (body.measureText(text) > widthValue - 20f && text.length > 8) text = text.dropLast(1)
            c.drawText(text, x + 10f, top + 34f, semibold)
        }

        try {
            newPage()
            val logo = branding.logoFile?.takeIf { it.isFile }?.let { BitmapFactory.decodeFile(it.absolutePath) }
            if (logo != null) {
                val maxLogo = 58f
                val scale = minOf(maxLogo / logo.width.coerceAtLeast(1), maxLogo / logo.height.coerceAtLeast(1))
                val w = logo.width * scale
                val h = logo.height * scale
                canvas?.drawBitmap(logo, null, android.graphics.RectF(left, y - 8f, left + w, y - 8f + h), null)
                logo.recycle()
            }
            val brandX = if (branding.logoFile?.isFile == true) left + 68f else left
            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 15f
                color = navy
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                letterSpacing = 0.04f
            }
            canvas?.drawText(branding.companyName.uppercase(Locale("es", "ES")), brandX, y + 12f, brandPaint)
            canvas?.drawText(branding.tagline.ifBlank { "SERVICIOS TÉCNICOS" }, brandX, y + 27f, muted)
            val documentLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 8f
                color = green
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                letterSpacing = 0.08f
            }
            canvas?.drawText("PROPUESTA ECONÓMICA", 553f - documentLabel.measureText("PROPUESTA ECONÓMICA"), y + 4f, documentLabel)
            canvas?.drawText("PRELIMINAR", 553f - title.measureText("PRELIMINAR"), y + 28f, title)
            y += 72f
            rule(navy, 1.5f)
            y += 17f
            canvas?.drawText("Preparada para", left, y, label)
            y += 18f
            canvas?.drawText(reservation.customerName.ifBlank { quotation.recipient.ifBlank { "Cliente" } }, left, y, title)
            y += 25f
            val gap = 10f
            val cardWidth = (right - left - gap * 2f) / 3f
            meta("Referencia", reservation.trackingCode, left, y, cardWidth)
            meta("Servicio", reservation.serviceCategory, left + cardWidth + gap, y, cardWidth)
            meta("Fecha de emisión", java.time.LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")), left + (cardWidth + gap) * 2f, y, cardWidth)
            y += 63f

            val totalText = currency.format(quotation.total)
            val totalBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF0F6F1.toInt() }
            canvas?.drawRoundRect(left, y, right, y + 76f, 9f, 9f, totalBg)
            canvas?.drawText("INVERSIÓN TOTAL PREVISTA", left + 16f, y + 22f, label)
            canvas?.drawText(totalText, left + 16f, y + 51f, amountPaint)
            val cupTotal = quotation.total.multiply(rate)
            val cupText = "Equivalente informativo: CUP ${NumberFormat.getNumberInstance(Locale("es", "CU")).format(cupTotal)}"
            canvas?.drawText(cupText, right - 16f - muted.measureText(cupText), y + 48f, muted)
            y += 91f

            if (quotation.includesBreakdown) {
                section("Desglose de materiales y servicios")
                val tableTop = y
                canvas?.drawRect(left, tableTop - 3f, right, tableTop + 19f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF2F4F7.toInt() })
                canvas?.drawText("CONCEPTO", left + 8f, tableTop + 11f, label)
                canvas?.drawText("CANTIDAD", 335f, tableTop + 11f, label)
                canvas?.drawText("PRECIO UNITARIO", 405f, tableTop + 11f, label)
                canvas?.drawText("IMPORTE", 553f - label.measureText("IMPORTE") - 8f, tableTop + 11f, label)
                y += 28f
                quotation.lines.forEach { line ->
                    val description = line.description.ifBlank { "Material / servicio" }
                    val internalNote = line.notes.trim().startsWith("auto_forecast:", ignoreCase = true)
                    val customerNote = line.notes.trim().takeUnless { it.isBlank() || internalNote }
                    val quantity = "${line.quantity.stripTrailingZeros().toPlainString()} ${line.unit}"
                    val unitPrice = "${line.currency} ${NumberFormat.getNumberInstance(Locale("es", "US")).format(line.unitPrice)}"
                    val lineAmount = if (line.currency == "CUP") "CUP ${NumberFormat.getNumberInstance(Locale("es", "CU")).format(line.total)}" else currency.format(line.total)
                    val descLines = description.split(Regex("\\s+")).chunked(6).map { it.joinToString(" ") }
                    val rowHeight = maxOf(29f, descLines.size * 11f + if (customerNote != null) 12f else 0f)
                    ensure(rowHeight + 3f)
                    descLines.forEachIndexed { index, text ->
                        canvas?.drawText(text.take(43), left + 8f, y + 10f + index * 11f, body)
                    }
                    if (customerNote != null) {
                        canvas?.drawText(customerNote.take(48), left + 8f, y + rowHeight - 3f, muted)
                    }
                    canvas?.drawText(quantity, 395f - body.measureText(quantity), y + 10f, body)
                    canvas?.drawText(unitPrice, 486f - body.measureText(unitPrice), y + 10f, body)
                    canvas?.drawText(lineAmount, right - 8f - body.measureText(lineAmount), y + 10f, semibold)
                    y += rowHeight
                    rule()
                }
                y += 8f
                val cupMaterials = "CUP ${NumberFormat.getNumberInstance(Locale("es", "CU")).format(quotation.materialsTotalCup)}"
                canvas?.drawText("Subtotal de materiales (CUP)", left, y + 10f, body)
                canvas?.drawText(cupMaterials, right - body.measureText(cupMaterials), y + 10f, semibold)
                y += 18f
                val usdMaterials = currency.format(quotation.materialsTotalUsd)
                canvas?.drawText("Equivalente de materiales (USD)", left, y + 10f, muted)
                canvas?.drawText(usdMaterials, right - muted.measureText(usdMaterials), y + 10f, muted)
                y += 25f
                canvas?.drawText("Mano de obra prevista (USD)", left, y + 10f, body)
                val labor = currency.format(quotation.laborAmount)
                canvas?.drawText(labor, right - semibold.measureText(labor), y + 10f, semibold)
                y += 18f
                val laborCup = "CUP ${NumberFormat.getNumberInstance(Locale("es", "CU")).format(quotation.laborAmount.multiply(rate))}"
                canvas?.drawText("Equivalente informativo de mano de obra", left, y + 10f, muted)
                canvas?.drawText(laborCup, right - muted.measureText(laborCup), y + 10f, muted)
                y += 26f
            }

            section("Tasa de cambio aplicada")
            wrapped("1 USD = ${rate.toPlainString()} CUP", left, right - left, semibold, 13f)
            wrapped("Fuente: Directorio Cubano · Fecha de referencia: ${quotation.exchangeRateAt}", left, right - left, muted, 12f)
            y += 7f

            section("Alcance y condiciones")
            wrapped("Este documento presenta una previsión económica inicial. No constituye precio definitivo ni factura.")
            wrapped("Importes y cantidades pueden variar según consumo real, disponibilidad y comportamiento de materiales, condiciones detectadas durante el montaje y exigencias técnicas del proceso.")
            wrapped("El importe final se determinará al concluir el trabajo, con materiales realmente consumidos y confirmados, mano de obra ejecutada y tasa USD/CUP vigente en la fecha de cierre.")
            wrapped("La tasa mostrada corresponde a esta previsión y no se reutiliza para calcular la factura final.")
            if (quotation.recipient.isNotBlank()) {
                y += 5f
                wrapped("Destinatario: ${quotation.recipient}", left, right - left, muted, 12f)
            }
            ensure(32f)
            y += 12f
            rule(navy, 1f)
            y += 13f
            val footerText = listOf(branding.email, branding.phone, branding.address).filter(String::isNotBlank).joinToString("  ·  ")
            if (footerText.isNotBlank()) wrapped(footerText, left, right - left, muted, 11f)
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
        private val closeout: JobCloseout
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
            y += 38f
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
