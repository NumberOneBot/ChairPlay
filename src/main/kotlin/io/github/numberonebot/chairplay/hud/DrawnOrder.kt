package io.github.numberonebot.chairplay.hud

import java.lang.Character.UnicodeBlock
import java.text.Bidi
import java.text.Normalizer

/**
 * [text] with its letters in the order and the shapes they are drawn in, from left to right.
 *
 * NanoVG puts letters one after another as they come. Hebrew and Arabic need more:
 *  - they run from right to left, with numbers and Latin words inside them from left to right;
 *  - an Arabic letter's shape depends on the letters it joins.
 * Cut a text to its width before this, never after: here its end may be on the left.
 */
internal fun drawnOrder(text: String): String {
    val chars = text.toCharArray()
    if (!Bidi.requiresBidi(chars, 0, chars.size)) return text
    val letters = Normalizer.normalize(text, Normalizer.Form.NFC).filterNot(::isVowelMark)
    val shaped = ArabicShapes.shape(letters)
    val bidi = Bidi(shaped, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT)
    val levels = ByteArray(bidi.runCount) { bidi.getRunLevel(it).toByte() }
    val runs = Array(bidi.runCount) { run ->
        val part = shaped.substring(bidi.getRunStart(run), bidi.getRunLimit(run))
        if (levels[run] % 2 == 0) part else StringBuilder(part).reverse().map { MIRRORED[it] ?: it }.joinToString("")
    }
    Bidi.reorderVisually(levels, 0, runs, 0, runs.size)
    // The invisible direction and joining marks have done their work, and a font may draw them as boxes.
    return runs.joinToString("").filterNot { Character.getType(it) == Character.FORMAT.toInt() }
}

/** A Hebrew or Arabic mark over or under a letter; NanoVG cannot place it there, and it would stand beside. */
private fun isVowelMark(char: Char): Boolean =
    Character.getType(char) == Character.NON_SPACING_MARK.toInt() &&
        UnicodeBlock.of(char).let { it == UnicodeBlock.HEBREW || it == UnicodeBlock.ARABIC }

private val MIRRORED = listOf("()", "[]", "{}", "<>", "«»", "‹›").flatMap { listOf(it[0] to it[1], it[1] to it[0]) }.toMap()

/** The shapes of Arabic letters, Persian and Urdu ones included. */
private object ArabicShapes {
    private class Shapes(var lone: Char? = null, var first: Char? = null, var middle: Char? = null, var last: Char? = null)

    private const val LAM = '\u0644'

    /** A line that stretches a word: it joins both its neighbours and has one shape. */
    private const val STRETCH = '\u0640'

    /** By letter, or by lam and the alef it becomes one sign with. Unicode names each shape and the letter it is of. */
    private val shapes: Map<String, Shapes> = buildMap {
        for (char in ('\uFB50'..'\uFBFF') + ('\uFE80'..'\uFEFC')) {
            val name = Character.getName(char.code) ?: continue
            val letters = Normalizer.normalize(char.toString(), Normalizer.Form.NFKC)
            if (letters.length > 1 && letters[0] != LAM) continue
            val of = getOrPut(letters) { Shapes() }
            when {
                name.endsWith("ISOLATED FORM") -> of.lone = char
                name.endsWith("INITIAL FORM") -> of.first = char
                name.endsWith("MEDIAL FORM") -> of.middle = char
                name.endsWith("FINAL FORM") -> of.last = char
            }
        }
        put(STRETCH.toString(), Shapes(STRETCH, STRETCH, STRETCH, STRETCH))
    }

    fun shape(text: String): String = buildString {
        var joined = false // the letter before reaches for this one
        var at = 0
        while (at < text.length) {
            val pair = text.substring(at, minOf(at + 2, text.length))
            val letter = if (pair.length == 2 && pair in shapes) pair else text.substring(at, at + 1)
            val of = shapes[letter]
            at += letter.length
            val before = joined && of?.last != null
            val after = of?.first != null && text.getOrNull(at)?.let { shapes[it.toString()]?.last } != null
            val shape = when {
                before && after -> of?.middle
                before -> of?.last
                after -> of?.first
                else -> of?.lone
            }
            if (shape != null) append(shape) else append(letter)
            joined = after
        }
    }
}
