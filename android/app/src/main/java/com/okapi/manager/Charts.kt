package com.okapi.manager

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.view.View
import java.io.File
import java.io.FileOutputStream

/** Histogramme groupé (une ou deux séries) dessiné à la main, sans bibliothèque. */
class BarChart(
    ctx: Context,
    private val labels: List<String>,
    private val series: List<List<Float?>>,
    private val colors: List<Int>,
    private val legend: List<String> = emptyList()
) : View(ctx) {

    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    private var sel = -1

    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w)
        setMeasuredDimension(width, (190 * d).toInt())
    }

    override fun performClick(): Boolean { super.performClick(); return true }

    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        if (e.action == android.view.MotionEvent.ACTION_UP) {
            val n = labels.size.coerceAtLeast(1)
            val i = (((e.x - 4 * d) / ((width - 8 * d) / n)).toInt()).coerceIn(0, n - 1)
            sel = if (sel == i) -1 else i
            invalidate(); performClick()
        }
        return e.action == android.view.MotionEvent.ACTION_DOWN || e.action == android.view.MotionEvent.ACTION_UP
    }

    private fun fmt(v: Float) = if (v == Math.floor(v.toDouble()).toFloat()) v.toInt().toString() else String.format("%.1f", v)

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val top = 22 * d
        val bottom = height - 22 * d
        val left = 4 * d
        val right = w - 4 * d
        val n = labels.size.coerceAtLeast(1)
        val max = (series.flatten().filterNotNull().maxOrNull() ?: 0f).coerceAtLeast(1f)
        val slot = (right - left) / n
        val groupW = slot * 0.78f
        val barW = groupW / series.size.coerceAtLeast(1)

        paint.color = Ui.LINE
        paint.strokeWidth = 1f * d
        for (g in 1..3) { val gy = bottom - (bottom - top) * g / 3f; paint.alpha = 90; c.drawLine(left, gy, right, gy, paint) }
        paint.alpha = 255
        c.drawLine(left, bottom, right, bottom, paint)
        if (sel in 0 until n) { paint.color = Ui.GL; c.drawRoundRect(RectF(left + slot * sel, top - 6 * d, left + slot * (sel + 1), bottom + 20 * d), 6 * d, 6 * d, paint) }

        txt.textSize = 9.5f * d
        for (i in 0 until n) {
            val x0 = left + slot * i + (slot - groupW) / 2
            for ((si, s) in series.withIndex()) {
                val v = s.getOrNull(i)
                if (v == null || v <= 0f) continue
                val h = (bottom - top) * (v / max)
                paint.color = colors[si % colors.size]
                val r = RectF(x0 + barW * si + 0.5f * d, bottom - h, x0 + barW * (si + 1) - 0.5f * d, bottom)
                c.drawRoundRect(r, 2 * d, 2 * d, paint)
                txt.color = Ui.INK
                txt.textSize = (if (series.size > 1) 8f else 9f) * d
                c.drawText(fmt(v), r.centerX(), bottom - h - 3 * d, txt)
            }
            txt.color = Ui.GREY
            txt.textSize = 9.5f * d
            c.drawText(labels[i], left + slot * i + slot / 2, bottom + 14 * d, txt)
        }
        if (sel in 0 until n) {
            val parts = series.indices.mapNotNull { si -> series[si].getOrNull(sel)?.let { v -> (if (legend.isNotEmpty()) legend.getOrNull(si) + " " else "") + fmt(v) } }
            val t = labels[sel] + " : " + (if (parts.isEmpty()) "—" else parts.joinToString(" · "))
            txt.textSize = 11f * d; txt.textAlign = Paint.Align.LEFT
            val tw = txt.measureText(t) + 16 * d
            val tx = (left + slot * sel + slot / 2 - tw / 2).coerceIn(left, right - tw)
            paint.color = Ui.INK
            c.drawRoundRect(RectF(tx, 2 * d, tx + tw, 22 * d), 8 * d, 8 * d, paint)
            txt.color = Ui.CARD
            c.drawText(t, tx + 8 * d, 16.5f * d, txt)
            txt.textAlign = Paint.Align.CENTER
        }
        if (legend.isNotEmpty() && sel < 0) {
            var x = left + 2 * d
            txt.textAlign = Paint.Align.LEFT
            txt.textSize = 10f * d
            for ((i, l) in legend.withIndex()) {
                paint.color = colors[i % colors.size]
                c.drawRect(x, 4 * d, x + 9 * d, 13 * d, paint)
                txt.color = Ui.INK
                c.drawText(l, x + 13 * d, 12.5f * d, txt)
                x += 13 * d + txt.measureText(l) + 14 * d
            }
            txt.textAlign = Paint.Align.CENTER
        }
    }
}

/** Grille d'activité : une ligne par proclamateur, une case par mois de l'année de service. */
class ActivityGrid(
    ctx: Context,
    private val rows: List<Pair<String, List<Int>>>, // 2 = a participé, 1 = rapport sans participation, 0 = rien, -1 = mois à venir
    private val monthLabels: List<String>
) : View(ctx) {

    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rowH = 24 * d
    private val head = 22 * d

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), (head + rowH * rows.size + 6 * d).toInt())
    }

    override fun onDraw(c: Canvas) {
        val nameW = width * 0.38f
        val cell = (width - nameW) / 12f
        txt.textSize = 9f * d
        txt.color = Ui.GREY
        txt.textAlign = Paint.Align.CENTER
        for (i in 0 until 12) c.drawText(monthLabels[i].take(1), nameW + cell * i + cell / 2, 14 * d, txt)
        for ((ri, row) in rows.withIndex()) {
            val y = head + rowH * ri
            if (ri % 2 == 0) {
                paint.color = Ui.SOFT
                c.drawRect(0f, y, width.toFloat(), y + rowH, paint)
            }
            txt.textAlign = Paint.Align.LEFT
            txt.textSize = 11f * d
            txt.color = Ui.INK
            var name = row.first
            while (txt.measureText(name) > nameW - 6 * d && name.length > 3) name = name.dropLast(1)
            c.drawText(name, 4 * d, y + rowH / 2 + 4 * d, txt)
            for (i in 0 until 12) {
                val st = row.second.getOrElse(i) { -1 }
                paint.color = when (st) {
                    2 -> Ui.G
                    1 -> Ui.AMBER
                    0 -> Ui.LINE
                    else -> Ui.SOFT
                }
                val cx = nameW + cell * i + cell / 2
                val rad = if (st == -1) 2.5f * d else 5.5f * d
                c.drawCircle(cx, y + rowH / 2, rad, paint)
            }
        }
    }
}

/** Petit générateur de PDF : titres, lignes libellé/valeur et tableaux. */
class PdfBuilder {
    private val doc = PdfDocument()
    private var page: PdfDocument.Page? = null
    private var canvas: Canvas? = null
    private var y = 0f
    private var n = 0
    private val pw = 595
    private val ph = 842
    private val m = 40f
    var footer = ""
    private val blue = Color.parseColor("#1250A8")
    private val pale = Color.parseColor("#E3ECF8")
    private val pTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 15f; typeface = Typeface.DEFAULT_BOLD; color = Color.WHITE }
    private val pText = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.5f; color = Color.rgb(20, 28, 46) }
    private val pBold = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.5f; typeface = Typeface.DEFAULT_BOLD; color = Color.rgb(20, 28, 46) }
    private val pSmall = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8f; color = Color.rgb(95, 107, 128) }
    private val pLine = Paint().apply { strokeWidth = 0.7f; color = Color.rgb(150, 160, 178) }
    private val pFrame = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 0.8f; color = Color.rgb(110, 122, 142) }

    private fun closePage() {
        val p = page ?: return
        val cv = canvas!!
        cv.drawLine(m, ph - 30f, pw - m, ph - 30f, pLine)
        cv.drawText(footer.ifBlank { "Okapi Manager" } + " · généré par Okapi Manager", m, ph - 18f, pSmall)
        val num = "Page $n"
        cv.drawText(num, pw - m - pSmall.measureText(num), ph - 18f, pSmall)
        doc.finishPage(p)
    }

    private fun newPage() {
        closePage()
        n++
        page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, n).create())
        canvas = page!!.canvas
        y = m
    }

    private fun ensure(h: Float) {
        if (page == null || y + h > ph - m - 10) newPage()
    }

    /** Bandeau d'en-tête façon formulaire : code du formulaire à droite, titre à gauche. */
    fun header(form: String, titre: String, sous: String = "") {
        ensure(60f)
        val cv = canvas!!
        cv.drawRect(m, y, pw - m, y + 46, Paint().apply { color = blue })
        cv.drawText(titre, m + 10, y + 20, pTitle)
        if (sous.isNotBlank()) cv.drawText(sous, m + 10, y + 36, Paint(pTitle).apply { textSize = 9.5f; typeface = Typeface.DEFAULT })
        val f = Paint(pTitle).apply { textSize = 20f }
        cv.drawText(form, pw - m - 10 - f.measureText(form), y + 30, f)
        y += 58
    }

    fun title(t: String) { header("", t) }

    fun pageBreak() { newPage() }

    /** Cases à cocher : (libellé, coché). */
    fun checks(items: List<Pair<String, Boolean>>) {
        for ((label, on) in items) {
            ensure(24f)
            val cv = canvas!!
            cv.drawRect(m + 2, y + 3, m + 14, y + 15, pFrame)
            if (on) { val p = Paint(pBold).apply { strokeWidth = 1.6f; color = blue; style = Paint.Style.STROKE }
                cv.drawLine(m + 4, y + 9, m + 7, y + 13, p); cv.drawLine(m + 7, y + 13, m + 13, y + 4, p) }
            var t = label
            while (pText.measureText(t) > pw - 2 * m - 24 && t.length > 2) t = t.dropLast(1)
            cv.drawText(t, m + 22, y + 13, pText)
            y += 22
        }
        y += 6
    }

    fun space(h: Float = 8f) { y += h }

    /** Lignes de signature façon formulaire : (étiquette gauche, étiquette droite) sous des pointillés. */
    fun signatures(gauche: String, droite: String) {
        ensure(60f)
        val cv = canvas!!
        y += 36
        val mid = pw / 2f
        cv.drawLine(m, y, mid + 20, y, pLine)
        cv.drawLine(mid + 60, y, pw - m, y, pLine)
        cv.drawText(gauche, m, y + 12, pSmall)
        cv.drawText(droite, mid + 60, y + 12, pSmall)
        y += 24
    }

    fun section(t: String) {
        ensure(26f)
        canvas!!.drawRect(m, y, pw - m, y + 20, Paint().apply { color = pale })
        canvas!!.drawText(t, m + 6, y + 14, Paint(pBold).apply { color = blue })
        y += 26
    }

    /** Cases à deux colonnes : petite étiquette, valeur en gras. */
    fun fields(items: List<Pair<String, String>>) {
        val w = (pw - 2 * m) / 2
        var i = 0
        while (i < items.size) {
            ensure(34f)
            for (j in 0..1) {
                val it = items.getOrNull(i + j) ?: continue
                val x = m + j * w
                canvas!!.drawRect(x, y, x + w, y + 32, pFrame)
                canvas!!.drawText(it.first, x + 5, y + 10, pSmall)
                var v = it.second
                while (pBold.measureText(v) > w - 10 && v.length > 2) v = v.dropLast(1)
                canvas!!.drawText(v, x + 5, y + 24, pBold)
            }
            y += 32; i += 2
        }
        y += 8
    }

    fun text(t: String, bold: Boolean = false) {
        val p = if (bold) pBold else pText
        val maxW = pw - 2 * m
        var line = ""
        for (word in t.split(" ")) {
            val test = if (line.isEmpty()) word else "$line $word"
            if (p.measureText(test) > maxW) {
                ensure(15f); canvas!!.drawText(line, m, y + 11, p); y += 15; line = word
            } else line = test
        }
        if (line.isNotEmpty()) { ensure(15f); canvas!!.drawText(line, m, y + 11, p); y += 15 }
    }

    fun line(label: String, value: String) {
        ensure(22f)
        canvas!!.drawText(label, m + 2, y + 13, pText)
        canvas!!.drawText(value, pw - m - 2 - pBold.measureText(value), y + 13, pBold)
        canvas!!.drawLine(m, y + 18, pw - m, y + 18, pLine)
        y += 22
    }

    fun table(headers: List<String>, rows: List<List<String>>, widths: List<Float>? = null, boldLast: Boolean = false) {
        val total = pw - 2 * m
        val w = widths ?: List(headers.size) { 1f }
        val sum = w.sum()
        val xs = ArrayList<Float>()
        var acc = m
        for (x in w) { xs.add(acc); acc += total * x / sum }
        xs.add(pw - m)
        fun wrap(t: String, p: Paint, cw: Float): List<String> {
            val out = ArrayList<String>(); var cur = ""
            for (word in t.split(" ")) {
                val test = if (cur.isEmpty()) word else "$cur $word"
                if (p.measureText(test) > cw && cur.isNotEmpty()) { out.add(cur); cur = word } else cur = test
            }
            out.add(cur); return out
        }
        fun row(cells: List<String>, bold: Boolean, shade: Int?) {
            val p = if (bold) pBold else pText
            val lines = cells.indices.map { wrap(cells[it], p, xs[it + 1] - xs[it] - 8) }
            val h = maxOf(20f, lines.maxOf { it.size } * 12f + 8f)
            ensure(h)
            if (shade != null) canvas!!.drawRect(m, y, pw - m, y + h, Paint().apply { color = shade })
            canvas!!.drawRect(m, y, pw - m, y + h, pFrame)
            for (i in cells.indices) {
                if (i > 0) canvas!!.drawLine(xs[i], y, xs[i], y + h, pLine)
                val ls = lines[i]
                var ty = y + (h - ls.size * 12f) / 2 + 9
                for (l in ls) {
                    val x = if (i == 0) xs[i] + 4 else xs[i] + (xs[i + 1] - xs[i] - p.measureText(l)) / 2
                    canvas!!.drawText(l, x, ty, p); ty += 12f
                }
            }
            y += h
        }
        row(headers, true, pale)
        for ((i, r) in rows.withIndex()) row(r, boldLast && i == rows.size - 1, if (boldLast && i == rows.size - 1) pale else null)
        y += 8
    }

    fun save(file: File) {
        closePage(); page = null
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
    }
}

/** Palette de l'application (thème clair ou sombre). */
object Ui {
    var dark = false
    var G = 0; var GD = 0; var GL = 0; var AMBER = 0; var AMBER_L = 0; var AMBER_T = 0; var BLUE = 0; var BLUE_L = 0
    var BG = 0; var CARD = 0; var INK = 0; var GREY = 0; var LINE = 0; var RED = 0; var SOFT = 0
    val AVATARS = listOf("#1250A8", "#1F9D8B", "#B5762A", "#7A4E9C", "#2F7DB5", "#A8483F").map { Color.parseColor(it) }
    private fun c(s: String) = Color.parseColor(s)
    fun apply(d: Boolean) {
        dark = d
        if (!d) {
            G = c("#1250A8"); GD = c("#0A2F6E"); GL = c("#E5EEFB"); AMBER = c("#D9962B"); AMBER_L = c("#FEF3D7"); AMBER_T = c("#7A4F07")
            BLUE = c("#127A58"); BLUE_L = c("#DDF3E9"); BG = c("#F2F4F8"); CARD = c("#FFFFFF"); INK = c("#0F172A"); GREY = c("#4B5568")
            LINE = c("#E2E8F0"); RED = c("#B3261E"); SOFT = c("#E8ECF3")
        } else {
            G = c("#3F80E4"); GD = c("#000000"); GL = c("#14233D"); AMBER = c("#F0B44C"); AMBER_L = c("#2A200C"); AMBER_T = c("#F7CD85")
            BLUE = c("#5FD3A6"); BLUE_L = c("#0E2A20"); BG = c("#000000"); CARD = c("#101216"); INK = c("#F4F6FA"); GREY = c("#A9B2C3")
            LINE = c("#232833"); RED = c("#F2B8B5"); SOFT = c("#1C212B")
        }
    }
    init { apply(false) }
}

/** Anneau de progression avec un pourcentage au centre. */
class Ring(ctx: Context, private val pct: Int, private val on: Int, private val off: Int, private val label: String, private val txtColor: Int) : View(ctx) {
    private val d = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension((104 * d).toInt(), (104 * d).toInt())
    override fun onDraw(c: Canvas) {
        val sw = 10 * d
        val r = RectF(sw, sw, width - sw, height - sw)
        p.strokeWidth = sw; p.color = off
        c.drawArc(r, 0f, 360f, false, p)
        p.color = on
        c.drawArc(r, -90f, 360f * pct.coerceIn(0, 100) / 100f, false, p)
        t.color = txtColor; t.textSize = 24 * d
        c.drawText("$pct%", width / 2f, height / 2f + 4 * d, t)
        t.typeface = Typeface.DEFAULT; t.textSize = 10 * d; t.alpha = 190
        c.drawText(label, width / 2f, height / 2f + 20 * d, t)
        t.typeface = Typeface.DEFAULT_BOLD; t.alpha = 255
    }
}

/** Icônes simples de la barre de navigation. */
class NavIcon(ctx: Context, private val kind: Int) : View(ctx) {
    private val d = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 2f * d; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    var tint: Int = Ui.GREY
        set(v) { field = v; invalidate() }
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension((26 * d).toInt(), (26 * d).toInt())
    override fun onDraw(c: Canvas) {
        p.color = tint
        val u = d
        when (kind) {
            0 -> { // accueil
                val path = android.graphics.Path()
                path.moveTo(4 * u, 12 * u); path.lineTo(13 * u, 4 * u); path.lineTo(22 * u, 12 * u)
                path.moveTo(7 * u, 10.5f * u); path.lineTo(7 * u, 21 * u); path.lineTo(19 * u, 21 * u); path.lineTo(19 * u, 10.5f * u)
                c.drawPath(path, p)
                c.drawLine(11 * u, 21 * u, 11 * u, 15 * u, p); c.drawLine(15 * u, 21 * u, 15 * u, 15 * u, p)
                c.drawLine(11 * u, 15 * u, 15 * u, 15 * u, p)
            }
            1 -> { // personnes
                c.drawCircle(10 * u, 9 * u, 3.6f * u, p)
                c.drawArc(RectF(3 * u, 15 * u, 17 * u, 29 * u), 180f, 180f, false, p)
                c.drawCircle(18.5f * u, 10 * u, 2.8f * u, p)
                c.drawArc(RectF(15 * u, 16 * u, 24 * u, 26 * u), 200f, 140f, false, p)
            }
            2 -> { // rapports
                c.drawRoundRect(RectF(5 * u, 4 * u, 21 * u, 23 * u), 3 * u, 3 * u, p)
                c.drawLine(9 * u, 10 * u, 17 * u, 10 * u, p)
                c.drawLine(9 * u, 14 * u, 17 * u, 14 * u, p)
                c.drawLine(9 * u, 18 * u, 13 * u, 18 * u, p)
            }
            3 -> { // documents
                val path = android.graphics.Path()
                path.moveTo(7 * u, 3 * u); path.lineTo(15 * u, 3 * u); path.lineTo(20 * u, 8 * u); path.lineTo(20 * u, 23 * u)
                path.lineTo(7 * u, 23 * u); path.close()
                path.moveTo(15 * u, 3 * u); path.lineTo(15 * u, 8 * u); path.lineTo(20 * u, 8 * u)
                c.drawPath(path, p)
                c.drawLine(10.5f * u, 14 * u, 16.5f * u, 14 * u, p); c.drawLine(10.5f * u, 18 * u, 16.5f * u, 18 * u, p)
            }
            else -> { // réglages
                for ((i, y) in listOf(7f, 13f, 19f).withIndex()) {
                    c.drawLine(4 * u, y * u, 22 * u, y * u, p)
                    val x = listOf(9f, 17f, 11f)[i]
                    p.style = Paint.Style.FILL; c.drawCircle(x * u, y * u, 2.6f * u, p); p.style = Paint.Style.STROKE
                }
            }
        }
    }
}
