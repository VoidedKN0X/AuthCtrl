package com.vknxworks.authctrl.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The same cases as in the Ctrl apps for Linux (plain_svg.rs). */
class PlainSvgTest {
    private fun plain(s: String) = PlainSvg.isPlain(s.toByteArray())

    private fun of(inside: String) = plain("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 24 24\">$inside</svg>")

    @Test fun iconsArePlain() {
        // As icon packs have them, as a drawing program writes them, as app catalogues have them.
        for (s in listOf(
            "<svg role=\"img\" viewBox=\"0 0 24 24\" xmlns=\"http://www.w3.org/2000/svg\"><title>GitHub</title><path d=\"M12 .297c-6.63 0-12 5.373-12 12z\"/></svg>",
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>\n<!-- Created with Inkscape (http://www.inkscape.org/) -->\n<!DOCTYPE svg PUBLIC \"-//W3C//DTD SVG 1.1//EN\" \"http://www.w3.org/Graphics/SVG/1.1/DTD/svg11.dtd\">\n<svg xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\" xmlns:svg=\"http://www.w3.org/2000/svg\" xmlns=\"http://www.w3.org/2000/svg\" xmlns:inkscape=\"x\" width=\"512px\" height=\"512\" viewBox=\"0 0 512 512\"><metadata><rdf:RDF><dc:title>A &amp; B</dc:title></rdf:RDF></metadata><inkscape:view a='1 > 0'/><svg:g style=\"fill:#ff0000;fill-opacity:1;stroke:none;filter:none\"><path d=\"M0 0h9\"/></svg:g></svg>\n",
            "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"100%\" height=\"100%\" viewBox=\"0,0,1024,1024\"><style type=\"text/css\"><![CDATA[ .st0{fill:#0095D5;} .st1{fill-opacity:.5;} ]]></style><defs><linearGradient id=\"a\"><stop offset=\"0\" style=\"stop-color:#fff;stop-opacity:0\"/></linearGradient><clipPath id=\"b\"><rect width=\"9\" height=\"9\"/></clipPath></defs><g clip-path=\"url(#b)\" opacity=\".5\"><circle class=\"st0\" r=\"9\" fill=\"url(#a)\"/></g><use href=\"#a\"/></svg>",
        )) assertTrue(s, plain(s))
        assertTrue(of("<g/>"))
    }

    @Test fun whatCouldCostMuchIsNot() {
        for (s in listOf(
            "<mask id=\"a\"/>", "<filter/>", "<svg:filter/>", "<pattern/>", "<marker/>",
            "<image/>", "<foreignObject/>", "<text/>", "<animate/>", "<a/>",
            "<script/>", "<switch/>", "<g filter=\"blur(9px)\"/>", "<g style=\"filter : blur(9px)\"/>", "<g style=\"f\\69lter:blur(9px)\"/>",
            "<g style=\"&#102;ilter:blur(9px)\"/>", "<g style=\"fil/**/ter:blur(9px)\"/>", "<path stroke-dasharray=\"0.001\"/>", "<style>@import url(a.css);</style>", "<style><![CDATA[g{filter:blur(9px)}]]></style>",
            "<style>rect+rect{fill:red}</style>", "<style>.a{fill:red} g ~ rect{fill:red}</style>", "<style>.a{fill:red}\nrect:nth-last-of-type(3n+7){fill:red}</style>",
            "<style>g{opacity:.5}</style>", "<style>path{clip-path:url(#a)}</style>", "<style>path{mask:url(#a)}</style>", "<style>path{mix-blend-mode:screen}</style>", "<g><![CDATA[ ]]></g>",
            "<g xmlns:x=\"http://www.w3.org/2000/svg\"><x:mask/></g>", "<g xmlns:x=\"http://www.w3.org&#47;2000/svg\"><x:mask/></g>", "<g a=\"<\"/>", "<g a=b/>", "<g",
            "<g>", "</g>", "<?xml-stylesheet href=\"a.css\"?>", "<!ENTITY a \"b\">",
        )) assertFalse(s, of(s))
        for (s in listOf(
            "<!DOCTYPE svg [<!ENTITY a \"b\">]><svg viewBox=\"0 0 9 9\"/>",
            "<?xml version=\"1.0\" encoding=\"UTF-7\"?><svg viewBox=\"0 0 9 9\"/>",
            "<?xml-stylesheet href=\"a\"?><svg viewBox=\"0 0 9 9\"/>",
            "hello",
            "",
            "<g/>",
            "<svg viewBox=\"0 0 9 9\"/><svg viewBox=\"0 0 9 9\"/>",
            "<svg viewBox=\"0 0 9 9\"/>x",
            "x<svg viewBox=\"0 0 9 9\"/>",
            "\u001f\u008b",
        )) assertFalse(s, plain(s))
        val head = "<svg xmlns=\"http://www.w3.org/2000/svg\""
        for (s in listOf(
            "",
            " width=\"9\"",
            " width=\"9999\" height=\"9\"",
            " width=\"1e9\" height=\"9\"",
            " width=\"nan\" height=\"9\"",
            " width=\"-9\" height=\"9\"",
            " width=\"30cm\" height=\"9\"",
            " viewBox=\"0 0 9999 9\"",
            " viewBox=\"0 0 9\"",
            " width=\"2000\" viewBox=\"0 0 1 9\"",
        )) assertFalse(s, plain("$head$s/>"))
        assertTrue(plain("$head width=\"9\" height=\"9pt\"/>"))
        assertFalse(PlainSvg.isPlain("<svg viewBox=\"0 0 9 9\">".toByteArray() + 0xFF.toByte() + "</svg>".toByteArray()))
    }

    @Test fun notTooMany() {
        fun nest(n: Int) = of("<g>".repeat(n) + "</g>".repeat(n))
        assertTrue(nest(PlainSvg.DEEP - 1))
        assertFalse(nest(PlainSvg.DEEP))
        for ((s, most) in listOf(
            "<g/>" to PlainSvg.ELEMENTS - 1,
            "<use/>" to PlainSvg.REPEATS,
            "<clipPath/>" to PlainSvg.REPEATS,
            "<g clip-path=\"url(#a)\"/>" to PlainSvg.REPEATS,
            "<g style=\"clip-path: url(#a)\"/>" to PlainSvg.REPEATS,
            "<g opacity=\".5\"/>" to PlainSvg.LAYERS,
            "<g style=\"fill:red; opacity : .5\"/>" to PlainSvg.LAYERS,
            "<linearGradient/>" to PlainSvg.GRADIENTS,
        )) {
            assertTrue(s, of(s.repeat(most)))
            assertFalse(s, of(s.repeat(most + 1)))
        }
        assertFalse(of(" ".repeat(PlainSvg.BYTES)))
        // Together too: shapes on a large picture, long paths, repeated ones, cut ones.
        fun on(side: Int, inside: String) = plain("<svg width=\"$side\" height=\"$side\">$inside</svg>")
        fun path(n: Int) = "<path d=\"M0 0${"h1".repeat(n / 2)}\"/>"
        // (However small it says it is: it is drawn at 144.)
        assertTrue(on(24, "<rect/>".repeat(2000)) && on(512, "<rect/>".repeat(200)))
        assertFalse(on(24, "<rect/>".repeat(2900)))
        assertFalse(on(1024, "<rect/>".repeat(200)))
        assertTrue(on(24, path(12_000)) && on(512, path(8_000)))
        assertFalse(on(1024, path(20_000)))
        assertTrue(on(24, "<use/>".repeat(8)) && on(512, path(1_000) + "<use/>"))
        assertFalse(on(512, path(4_000) + "<use/>".repeat(4)))
        assertTrue(on(512, "<clipPath><rect/></clipPath>" + "<rect/>".repeat(100)))
        assertFalse(on(512, "<clipPath>${path(8_000)}</clipPath>" + "<rect/>".repeat(100)))
    }

    /** Drawings made to never end: masks inside masks, patterns inside patterns. A few kilobytes each. */
    @Test fun endlessDrawingsAreNot() {
        for (kind in listOf("mask", "pattern")) {
            val s = (1..20).joinToString("") { i -> "<$kind id=\"a$i\">" + "<rect width=\"9\" height=\"9\" $kind=\"url(#a${i - 1})\"/>".repeat(4) + "</$kind>" }
            assertTrue(SvgSafety.isSafe("<svg viewBox=\"0 0 9 9\">$s</svg>".toByteArray()))
            assertFalse(of(s))
        }
    }

    /** Drawing one of these ends the whole app (seen on a phone), so it can't be caught either. */
    @Test fun nothingPointsAtItself() {
        for (s in listOf(
            "<g id=\"a\"><use href=\"#a\"/></g>", "<use id=\"a\" xlink:href=\" #a \"/>", "<symbol id=\"a\"><g><use href='#a'/></g></symbol>",
            "<g id=\"a\"><use href=\"#b\"/></g><g id=\"b\"><use href=\"#c\"/></g><g id=\"c\"><use href=\"#a\"/></g>",
            "<clipPath id=\"a\" clip-path=\"url(#a)\"/>", "<clipPath id=\"a\"><rect clip-path=\"url( '#b' )\"/></clipPath><clipPath id=\"b\"><rect style=\"fill:red;clip-path:url(#a)\"/></clipPath>",
            "<clipPath id=\"a\"><use href=\"#u\"/></clipPath><rect id=\"u\" clip-path=\"url(#a)\"/>",
            "<linearGradient id=\"a\" href=\"#b\"/><linearGradient id=\"b\" href=\"#a\"/>", "<g x:id=\"b\" id=\"a\"><use href=\"#a\"/></g>",
            "<g id=\"a\"><use href=\"\\#a\"/></g>", "<g id=\"a&amp;\"><use href=\"#a&amp;\"/></g>",
        )) assertFalse(s, of(s))
        assertFalse(plain("<svg id=\"a\" xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 24 24\"><use href=\"#a\"/></svg>"))
        // In a row, without a ring: some, not many. (Whichever comes first.)
        fun row(n: Int) = (0 until n).map { "<linearGradient id=\"a$it\" xlink:href=\"#a${it + 1}\"/>" }
        assertTrue(of(row(30).joinToString("")) && of(row(30).reversed().joinToString("")))
        assertFalse(of(row(40).joinToString("")) || of(row(40).reversed().joinToString("")))
        // One after another isn't a ring, and the same thing may be used twice.
        assertTrue(of("<g id=\"r\"><path id=\"a\"/><g id=\"b\"><use href=\"#a\"/></g><use href=\"#b\"/><use href=\"#b\"/></g>"))
        assertTrue(of("<linearGradient id=\"a\"/><linearGradient id=\"b\" href=\"#a\"/><clipPath id=\"c\"><path/></clipPath><path id=\"d\" fill=\"url(#b)\" clip-path=\"url(#c)\"/>"))
    }
}
