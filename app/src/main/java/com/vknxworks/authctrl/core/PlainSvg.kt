package com.vknxworks.authctrl.core

import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Whether a drawing (SVG) is simple enough to be shown as a small picture or an icon. The same limits as in the Ctrl
 * apps for Linux (plain_svg.rs).
 *
 * A drawing of a few kilobytes can be made so that no program is ever done with it: it keeps a processor core busy
 * until the app is closed. Icons are simple. So only what is surely simple is drawn, and whatever this isn't sure about
 * isn't.
 */
object PlainSvg {
    /** The most bytes, elements, elements inside each other. */
    const val BYTES = 200_000
    const val ELEMENTS = 3_000
    const val DEEP = 32

    /** The most of these each, as they repeat what they point at: clipPath, use, clip-path=. */
    const val REPEATS = 8

    /** The most see-through groups: each is a picture of its own while it is drawn. */
    const val LAYERS = 32
    const val GRADIENTS = 200

    /** The most that may point at each other one after another. */
    private const val CHAIN = 32

    /** The widest and highest a drawing may say it is. */
    private const val SIDE = 2_048.0

    /** An account picture is drawn this wide and high (IconImages), however small the drawing says it is. */
    private const val SHOWN = 144.0

    /** The most seconds the worst drawing with the same numbers takes on one core of a PC; an icon takes a hundredth. */
    private const val SECONDS = 0.75

    /**
     * What an icon is made of. Everything else could cost much, or isn't needed: masks, filters, patterns, markers,
     * pictures and web pages inside, text, animations.
     */
    private val KNOWN = setOf(
        "svg", "g", "path", "rect", "circle", "ellipse", "line", "polyline", "polygon", "defs", "title", "desc", "metadata",
        "lineargradient", "radialgradient", "stop", "clippath", "use", "symbol", "style",
    )
    private val SHAPES = setOf("path", "rect", "circle", "ellipse", "line", "polyline", "polygon")
    private const val SVG_NAMES = "http://www.w3.org/2000/svg"

    fun isPlain(bytes: ByteArray): Boolean {
        if (bytes.size > BYTES) return false
        val text = try {
            Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        } catch (_: java.nio.charset.CharacterCodingException) {
            return false
        }
        return try {
            Walk(text).plain()
        } catch (_: NotPlain) {
            false
        }
    }

    private class NotPlain : Exception(null, null, false, false)

    private fun no(): Nothing = throw NotPlain()

    /** What drawing it can cost at the very most, in seconds, measured with the worst drawings that could be made. */
    private class Cost {
        /** Shapes, and all elements; "use" doubles whatever is drawn, each time. */
        var shapes = 0.0
        var elements = 0.0
        var uses = 0

        /** Lines and curves: a long path crosses itself, so twice as long is almost three times as slow. */
        var paths = 0.0

        /** What stands in a clipPath is worked out again for each shape it cuts. */
        var cuts = 0.0
        var sheet = 0.0
        var stops = 0.0

        fun seconds(w: Double, h: Double): Double {
            // (Something cut costs as much on a small picture.)
            val scale = sqrt(max(w, h) / 1024)
            val path = 1.2e-6 * if (cuts > 0) 1.3 * max(scale, 1.0) else scale
            val shape = 4e-5 + w * h * 1.1e-8 * (1 + stops / 100) + cuts * path
            return 2.0.pow(uses) * (shapes * shape + paths * path) + elements * 1e-4 * (1 + sheet / 5000)
        }
    }

    private class Walk(text: String) {
        private val s = text.trimStart('\uFEFF').trimStart()
        private val cost = Cost()
        private val open = ArrayList<String>()
        private var elements = 0
        private var clips = 0
        private var uses = 0
        private var clipped = 0
        private var layers = 0
        private var gradients = 0
        private var size = 0.0 to 0.0

        /** The names of the elements open now, and what each named element, or one inside it, points at. */
        private val names = ArrayList<List<String>>()
        private val points = HashMap<String, MutableSet<String>>()

        fun plain(): Boolean {
            var at = 0
            while (true) {
                if (clips > REPEATS || uses > REPEATS || clipped > REPEATS || layers > LAYERS || gradients > GRADIENTS) no()
                // Text between the tags: only blanks, or words inside a title, a description or notes.
                val i = s.indexOf('<', at)
                if (i < 0) {
                    noRing()
                    cost.shapes += layers
                    return elements > 0 && open.isEmpty() && s.substring(at).isBlank() && cost.seconds(max(size.first, SHOWN), max(size.second, SHOWN)) <= SECONDS
                }
                if (open.lastOrNull() == STYLE) sheet(s.substring(at, i)) else if (open.isEmpty() && s.substring(at, i).isNotBlank()) no()
                at = when {
                    s.startsWith("<!--", i) -> end("-->", i + 4)
                    s.startsWith("<![CDATA[", i) -> {
                        // Only as many programs write it: around a style.
                        val end = end("]]>", i + 9)
                        if (open.lastOrNull() != STYLE) no()
                        sheet(s.substring(i + 9, end - 3))
                        end
                    }
                    else -> tagEnd(i).also { tag(s.substring(i + 1, it)) } + 1
                }
            }
        }

        private fun end(mark: String, from: Int): Int = s.indexOf(mark, from).takeIf { it >= 0 }?.plus(mark.length) ?: no()

        private fun sheet(words: String) {
            style(words)
            // Rules about an element's neighbours, or its place among them, look at all of these again for each element.
            if (words.split('}').any { rule -> rule.substringBefore('{').any { it in "+~:" } }) no()
            cost.sheet += words.length
            layers += seeThrough(words)
        }

        /** Where the tag at [from] ends: ">" may also stand in a value. */
        private fun tagEnd(from: Int): Int {
            var quote = 0.toChar()
            for (i in from + 1 until s.length) {
                val c = s[i]
                when {
                    c == '<' -> no()
                    quote != 0.toChar() -> if (c == quote) quote = 0.toChar()
                    c == '"' || c == '\'' -> quote = c
                    c == '>' -> return i
                }
            }
            no()
        }

        private fun tag(all: String) {
            when (all.firstOrNull()) {
                '?' -> {
                    // Only the line at the start, and only in the usual letters: in others it could be read as something else.
                    if (!all.startsWith("?xml") || !all.endsWith("?") || elements > 0) no()
                    val rest = all.substring(4, all.length - 1)
                    if (rest.isEmpty() || !blank(rest[0]) || attributes(rest).any { (n, v) -> n == "encoding" && v.lowercase() !in listOf("utf-8", "utf8", "us-ascii", "ascii") }) no()
                }
                // A document type that adds nothing of its own.
                '!' -> if (elements > 0 || !all.startsWith("!DOCTYPE") || '[' in all) no()
                '/' -> if (open.isEmpty() || open.removeAt(open.size - 1) != all.substring(1).trimEnd()) no() else names.removeAt(names.size - 1)
                else -> element(all.removeSuffix("/"), all.endsWith("/"))
            }
        }

        private fun element(tag: String, closed: Boolean) {
            val name = tag.takeWhile { !blank(it) }
            val attributes = attributes(tag.substring(name.length))
            elements++
            if (elements > ELEMENTS || open.size >= DEEP || (elements > 1 && open.isEmpty())) no()
            // "svg:path" is a path. Notes of drawing programs have a prefix of their own, and aren't drawn.
            val prefix = name.substringBefore(':', "")
            val ours = prefix.isEmpty() || prefix == "svg"
            val local = name.substringAfter(':').lowercase()
            if (elements == 1 && !(ours && local == "svg") || ours && local !in KNOWN || !ours && open.lastOrNull() == STYLE) no()
            if (elements == 1) size = size(attributes)
            if (ours) count(local, attributes)
            attributes.forEach { (n, v) -> attribute(n, v) }
            names += attributes.filter { it.first.substringAfter(':').lowercase() == "id" }.map { it.second.trim() }
            attributes.forEach { (n, v) -> reference(n.lowercase(), v) }
            if (closed) names.removeAt(names.size - 1) else open += if (ours && local == STYLE) STYLE else name
        }

        /** Remembers what "use", a clip-path or a gradient points at. */
        private fun reference(n: String, v: String) {
            val to = when {
                n.substringAfter(':') == "href" -> v
                n == "clip-path" -> v
                n == STYLE && "clip-path" in v.lowercase() -> v.lowercase().substringAfter("clip-path").let { v.takeLast(it.length) }
                else -> return
            }
            if (to.any { it == '&' || it == '\\' } && '#' in to) no()
            val targets = to.split('#').drop(1).map { t -> t.takeWhile { !blank(it) && it != ')' && it != '"' && it != '\'' } }
            names.flatten().forEach { points.getOrPut(it) { HashSet() } += targets }
        }

        /** Not one that points at itself, also by way of others, nor too many at each other in a row: drawing that ends the whole app. */
        private fun noRing() {
            // How many come after a name; -1 while that is being counted.
            val after = HashMap<String, Int>()
            fun from(name: String): Int {
                after[name]?.let { return if (it < 0) no() else it }
                after[name] = -1
                val n = points[name].orEmpty().maxOfOrNull { from(it) + 1 } ?: 0
                if (n > CHAIN) no()
                after[name] = n
                return n
            }
            points.keys.forEach(::from)
        }

        private fun count(local: String, attributes: List<Pair<String, String>>) {
            if (local == "clippath") clips++
            if (local == "use") uses++
            if (local.endsWith("gradient")) gradients++
            val long = attributes.filter { it.first == "d" || it.first == "points" }.sumOf { length(it.second) }.pow(1.5)
            cost.elements++
            if (local == "stop") cost.stops++
            cost.uses = uses
            if (open.any { it.lowercase().endsWith("clippath") }) {
                cost.cuts += long + 1000
            } else if (local in SHAPES) {
                cost.shapes++
                cost.paths += long
            }
        }

        private fun attribute(name: String, v: String) {
            // No other name for the drawing's own elements, or it could be anything.
            if (name.startsWith("xmlns:") && name != "xmlns:svg" && v.trim() == SVG_NAMES || name == "xmlns:svg" && v != SVG_NAMES) no()
            val n = name.lowercase()
            if (n == "clip-path" || n == STYLE && "clip-path" in v.lowercase()) clipped++
            when (n) {
                STYLE -> {
                    style(v)
                    layers += seeThrough(v)
                }
                // (Written out here it is harmless when it says nothing.)
                "filter", "mask", "marker", "marker-start", "marker-mid", "marker-end", "stroke-dasharray" -> if (v.trim() != "none") no()
                "opacity", "mix-blend-mode", "isolation" -> layers++
            }
        }
    }

    private const val STYLE = "style"

    private fun blank(c: Char) = c == ' ' || c == '\t' || c == '\r' || c == '\n'

    /** How long the lines are, in letters. Few letters can make a very large curve: arcs, and "T", which goes further each time. */
    private fun length(d: String): Double = d.length * if (d.contains('T', true)) 3.0 else if (d.contains('A', true)) 1.6 else 1.0

    /** The names and values in a tag; not one that isn't written as usual, or holds a letter written as a number. */
    private fun attributes(tag: String): List<Pair<String, String>> {
        val all = ArrayList<Pair<String, String>>()
        var s = tag.trimStart()
        while (s.isNotEmpty()) {
            val i = s.indexOf('=')
            if (i < 0) no()
            val name = s.substring(0, i).trimEnd()
            val v = s.substring(i + 1).trimStart()
            val q = v.firstOrNull()
            if (q != '"' && q != '\'') no()
            val end = v.indexOf(q, 1)
            if (end < 0) no()
            val value = v.substring(1, end)
            if (name.isEmpty() || name.any { it.isWhitespace() || it == '&' } || "&#" in value) no()
            all += name to value
            s = v.substring(end + 1).trimStart()
        }
        return all
    }

    private val COSTLY = listOf("filter:", "mask:", "mask-image:", "marker:", "marker-start:", "marker-mid:", "marker-end:", "stroke-dasharray:")

    private fun bare(s: String) = s.lowercase().filterNot(Char::isWhitespace)

    private fun places(s: String, word: String) = generateSequence(s.indexOf(word).takeIf { it >= 0 }) { i -> s.indexOf(word, i + word.length).takeIf { it >= 0 } }

    /** What may stand in a style: no letters written as numbers, nothing from elsewhere, none of the costly things. */
    private fun style(s: String) {
        val bare = bare(s)
        // (A clip-path in a sheet could stand for thousands of elements; in an element's own style it is counted.)
        if (s.any { it == '\\' || it == '@' || it == '&' } || "/*" in s || '{' in s && ("clip-path" in bare || s.length > 20_000) ||
            COSTLY.any { w -> places(bare, w).any { !bare.startsWith("none", it + w.length) } }
        ) no()
    }

    /** How many see-through groups a style can make. One in a sheet counts for all there may be. */
    private fun seeThrough(s: String): Int {
        val bare = bare(s)
        val n = places(bare, "opacity:").count { it == 0 || bare[it - 1] != '-' } + places(bare, "mix-blend-mode:").count() + places(bare, "isolation:").count()
        return if ('{' in bare) n * (LAYERS + 1) else n
    }

    /** The drawing says how large it is, and that isn't much. */
    private fun size(a: List<Pair<String, String>>): Pair<Double, Double> {
        fun of(name: String) = a.firstOrNull { it.first == name }?.second?.trim()
        fun fits(v: Double?): Double = v?.takeIf { it > 0 && it <= SIDE } ?: no()
        // (null: not said, or in parts of the page.)
        fun side(name: String): Double? {
            val v = of(name) ?: return null
            if (v.endsWith("%")) return null
            val by = if (v.endsWith("pt")) 4.0 / 3 else 1.0
            return fits(number(v.removeSuffix("pt").removeSuffix("px").trim())?.times(by))
        }
        val w = side("width")
        val h = side("height")
        if (w != null && h != null) return w to h
        // Without its own: that of its view box, or as much as goes with the other side.
        val b = of("viewBox")?.split(' ', ',', '\t', '\n')?.filter(String::isNotEmpty)?.map { number(it) ?: no() } ?: no()
        val bw = fits(b.getOrNull(2))
        val bh = fits(b.getOrNull(3))
        return fits(w ?: max(bw, h?.let { it * bw / bh } ?: 0.0)) to fits(h ?: max(bh, w?.let { it * bh / bw } ?: 0.0))
    }

    private val NUMBER = Regex("[-+]?[0-9.]+([eE][-+]?[0-9]+)?")

    private fun number(s: String): Double? = s.takeIf(NUMBER::matches)?.toDoubleOrNull()
}
