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

    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w)
        setMeasuredDimension(width, (190 * d).toInt())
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
        c.drawLine(left, bottom, right, bottom, paint)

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
        if (legend.isNotEmpty()) {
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
    private val pTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 17f; typeface = Typeface.DEFAULT_BOLD }
    private val pText = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.5f }
    private val pBold = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.5f; typeface = Typeface.DEFAULT_BOLD }
    private val pLine = Paint().apply { strokeWidth = 0.7f; color = Color.GRAY }

    private fun newPage() {
        page?.let { doc.finishPage(it) }
        n++
        page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, n).create())
        canvas = page!!.canvas
        y = m + 8
    }

    private fun ensure(h: Float) {
        if (page == null || y + h > ph - m) newPage()
    }

    fun title(t: String) {
        ensure(30f)
        canvas!!.drawText(t, m, y + 14, pTitle)
        y += 30
    }

    fun space(h: Float = 8f) { y += h }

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
        ensure(16f)
        canvas!!.drawText(label, m, y + 11, pText)
        canvas!!.drawText(value, pw - m - pBold.measureText(value), y + 11, pBold)
        canvas!!.drawLine(m, y + 14, pw - m, y + 14, pLine)
        y += 18
    }

    fun table(headers: List<String>, rows: List<List<String>>, widths: List<Float>? = null) {
        val total = pw - 2 * m
        val w = widths ?: List(headers.size) { 1f }
        val sum = w.sum()
        val xs = ArrayList<Float>()
        var acc = m
        for (x in w) { xs.add(acc); acc += total * x / sum }
        xs.add(pw - m)
        fun row(cells: List<String>, bold: Boolean, h: Float) {
            ensure(h)
            val p = if (bold) pBold else pText
            canvas!!.drawRect(m, y, pw - m, y + h, Paint().apply { style = Paint.Style.STROKE; strokeWidth = 0.7f; color = Color.GRAY })
            for (i in cells.indices) {
                if (i > 0) canvas!!.drawLine(xs[i], y, xs[i], y + h, pLine)
                var t = cells[i]
                val cw = xs[i + 1] - xs[i] - 8
                while (p.measureText(t) > cw && t.length > 2) t = t.dropLast(1)
                canvas!!.drawText(t, xs[i] + 4, y + h / 2 + 4, p)
            }
            y += h
        }
        row(headers, true, 22f)
        for (r in rows) row(r, false, 20f)
        y += 6
    }

    fun save(file: File) {
        page?.let { doc.finishPage(it) }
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
            G = c("#1250A8"); GD = c("#08347C"); GL = c("#E3ECF8"); AMBER = c("#D9962B"); AMBER_L = c("#FBEFD5"); AMBER_T = c("#8A5A0E")
            BLUE = c("#1F9D8B"); BLUE_L = c("#DDF3EF"); BG = c("#F1F4F9"); CARD = c("#FFFFFF"); INK = c("#131C2E"); GREY = c("#5F6B80")
            LINE = c("#E0E6F0"); RED = c("#B3261E"); SOFT = c("#ECEFF5")
        } else {
            G = c("#3C78D8"); GD = c("#0B1F44"); GL = c("#1D2B47"); AMBER = c("#E0A43A"); AMBER_L = c("#3A2D14"); AMBER_T = c("#F0C066")
            BLUE = c("#35B8A4"); BLUE_L = c("#15332F"); BG = c("#0E1420"); CARD = c("#172033"); INK = c("#E8EDF7"); GREY = c("#9AA7BD")
            LINE = c("#26324A"); RED = c("#F2B8B5"); SOFT = c("#202B42")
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
            3 -> { // documents / analyses
                c.drawLine(5 * u, 22 * u, 21 * u, 22 * u, p)
                c.drawRoundRect(RectF(6 * u, 13 * u, 10 * u, 22 * u), 1 * u, 1 * u, p)
                c.drawRoundRect(RectF(11 * u, 7 * u, 15 * u, 22 * u), 1 * u, 1 * u, p)
                c.drawRoundRect(RectF(16 * u, 3 * u, 20 * u, 22 * u), 1 * u, 1 * u, p)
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
