package com.nirowear.chat

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.nirowear.R

internal enum class MathCategory(
    @param:StringRes val labelRes: Int,
) {
    KEYPAD(R.string.chat_math_cat_keypad),
    GREEK(R.string.chat_math_cat_greek),
    OPERATORS(R.string.chat_math_cat_operators),
    RELATIONS(R.string.chat_math_cat_relations),
    LOGIC_SETS(R.string.chat_math_cat_sets),
    ARROWS(R.string.chat_math_cat_arrows),
    STRUCTURES(R.string.chat_math_cat_structures),
    FUNCTIONS(R.string.chat_math_cat_functions),
}

internal data class MathKey(
    val label: String,
    val insert: String,
    @param:StringRes val descriptionRes: Int,
    val isRaw: Boolean = false,
    val unicodeInsert: String = label,
    val forceMathWrap: Boolean = false,
)

internal object MathPalette {
    val keysByCategory: Map<MathCategory, List<MathKey>> =
        linkedMapOf(
            MathCategory.KEYPAD to
                listOf(
                    MathKey("1", "1", R.string.chat_math_key_1, isRaw = true),
                    MathKey("2", "2", R.string.chat_math_key_2, isRaw = true),
                    MathKey("3", "3", R.string.chat_math_key_3, isRaw = true),
                    MathKey("4", "4", R.string.chat_math_key_4, isRaw = true),
                    MathKey("5", "5", R.string.chat_math_key_5, isRaw = true),
                    MathKey("6", "6", R.string.chat_math_key_6, isRaw = true),
                    MathKey("7", "7", R.string.chat_math_key_7, isRaw = true),
                    MathKey("8", "8", R.string.chat_math_key_8, isRaw = true),
                    MathKey("9", "9", R.string.chat_math_key_9, isRaw = true),
                    MathKey("0", "0", R.string.chat_math_key_0, isRaw = true),
                    MathKey(".", ".", R.string.chat_math_key_dot, isRaw = true),
                    MathKey(",", ",", R.string.chat_math_key_comma, isRaw = true),
                    MathKey("+", "+", R.string.chat_math_key_plus, isRaw = true),
                    MathKey("-", "-", R.string.chat_math_key_minus, isRaw = true),
                    MathKey("=", "=", R.string.chat_math_key_equals, isRaw = true),
                    MathKey("(", "(", R.string.chat_math_key_lparen, isRaw = true),
                    MathKey(")", ")", R.string.chat_math_key_rparen, isRaw = true),
                    MathKey("/", "/", R.string.chat_math_key_slash, isRaw = true),
                    MathKey("^", "^", R.string.chat_math_key_caret, isRaw = true),
                    MathKey("_", "_", R.string.chat_math_key_underscore, isRaw = true),
                    MathKey("$", "$", R.string.chat_math_key_dollar, isRaw = true),
                ),
            MathCategory.GREEK to
                listOf(
                    MathKey("α", "\\alpha", R.string.chat_math_key_alpha),
                    MathKey("β", "\\beta", R.string.chat_math_key_beta),
                    MathKey("γ", "\\gamma", R.string.chat_math_key_gamma),
                    MathKey("δ", "\\delta", R.string.chat_math_key_delta),
                    MathKey("ε", "\\epsilon", R.string.chat_math_key_epsilon),
                    MathKey("θ", "\\theta", R.string.chat_math_key_theta),
                    MathKey("λ", "\\lambda", R.string.chat_math_key_lambda),
                    MathKey("μ", "\\mu", R.string.chat_math_key_mu),
                    MathKey("π", "\\pi", R.string.chat_math_key_pi),
                    MathKey("ρ", "\\rho", R.string.chat_math_key_rho),
                    MathKey("σ", "\\sigma", R.string.chat_math_key_sigma),
                    MathKey("τ", "\\tau", R.string.chat_math_key_tau),
                    MathKey("φ", "\\phi", R.string.chat_math_key_phi),
                    MathKey("ψ", "\\psi", R.string.chat_math_key_psi),
                    MathKey("ω", "\\omega", R.string.chat_math_key_omega),
                    MathKey("Δ", "\\Delta", R.string.chat_math_key_cap_delta),
                    MathKey("Σ", "\\Sigma", R.string.chat_math_key_cap_sigma),
                    MathKey("Ω", "\\Omega", R.string.chat_math_key_cap_omega),
                ),
            MathCategory.OPERATORS to
                listOf(
                    MathKey("±", "\\pm", R.string.chat_math_key_pm),
                    MathKey("∓", "\\mp", R.string.chat_math_key_mp),
                    MathKey("×", "\\times", R.string.chat_math_key_times),
                    MathKey("÷", "\\div", R.string.chat_math_key_div),
                    MathKey("·", "\\cdot", R.string.chat_math_key_cdot),
                    MathKey("∘", "\\circ", R.string.chat_math_key_circ),
                    MathKey("∞", "\\infty", R.string.chat_math_key_infty),
                    MathKey("∂", "\\partial", R.string.chat_math_key_partial),
                    MathKey("∇", "\\nabla", R.string.chat_math_key_nabla),
                ),
            MathCategory.RELATIONS to
                listOf(
                    MathKey("≠", "\\neq", R.string.chat_math_key_neq),
                    MathKey("≈", "\\approx", R.string.chat_math_key_approx),
                    MathKey("≡", "\\equiv", R.string.chat_math_key_equiv),
                    MathKey("≤", "\\leq", R.string.chat_math_key_leq),
                    MathKey("≥", "\\geq", R.string.chat_math_key_geq),
                    MathKey("≪", "\\ll", R.string.chat_math_key_ll),
                    MathKey("≫", "\\gg", R.string.chat_math_key_gg),
                    MathKey("∝", "\\propto", R.string.chat_math_key_propto),
                    MathKey("∼", "\\sim", R.string.chat_math_key_sim),
                ),
            MathCategory.LOGIC_SETS to
                listOf(
                    MathKey("∈", "\\in", R.string.chat_math_key_in),
                    MathKey("∉", "\\notin", R.string.chat_math_key_notin),
                    MathKey("⊂", "\\subset", R.string.chat_math_key_subset),
                    MathKey("⊆", "\\subseteq", R.string.chat_math_key_subseteq),
                    MathKey("∪", "\\cup", R.string.chat_math_key_cup),
                    MathKey("∩", "\\cap", R.string.chat_math_key_cap),
                    MathKey("∅", "\\emptyset", R.string.chat_math_key_emptyset),
                    MathKey("∀", "\\forall", R.string.chat_math_key_forall),
                    MathKey("∃", "\\exists", R.string.chat_math_key_exists),
                    MathKey("¬", "\\neg", R.string.chat_math_key_neg),
                    MathKey("∧", "\\land", R.string.chat_math_key_land),
                    MathKey("∨", "\\lor", R.string.chat_math_key_lor),
                ),
            MathCategory.ARROWS to
                listOf(
                    MathKey("→", "\\to", R.string.chat_math_key_to),
                    MathKey("←", "\\leftarrow", R.string.chat_math_key_leftarrow),
                    MathKey("↔", "\\leftrightarrow", R.string.chat_math_key_leftrightarrow),
                    MathKey("⇒", "\\Rightarrow", R.string.chat_math_key_implies),
                    MathKey("⇐", "\\Leftarrow", R.string.chat_math_key_impliedby),
                    MathKey("⇔", "\\Leftrightarrow", R.string.chat_math_key_iff),
                    MathKey("↦", "\\mapsto", R.string.chat_math_key_mapsto),
                    MathKey("↑", "\\uparrow", R.string.chat_math_key_uparrow),
                    MathKey("↓", "\\downarrow", R.string.chat_math_key_downarrow),
                ),
            MathCategory.STRUCTURES to
                listOf(
                    MathKey("a/b", "\\frac{}{}", R.string.chat_math_key_frac, forceMathWrap = true),
                    MathKey("√x", "\\sqrt{}", R.string.chat_math_key_sqrt, forceMathWrap = true),
                    MathKey("xⁿ", "^{}", R.string.chat_math_key_sup, forceMathWrap = true),
                    MathKey("xₙ", "_{}", R.string.chat_math_key_sub, forceMathWrap = true),
                    MathKey("|x|", "\\left|\\right|", R.string.chat_math_key_abs, forceMathWrap = true),
                    MathKey("∑", "\\sum_{}^{}", R.string.chat_math_key_sum, forceMathWrap = true),
                    MathKey("∫", "\\int_{}^{}", R.string.chat_math_key_int, forceMathWrap = true),
                    MathKey("lim", "\\lim_{}", R.string.chat_math_key_lim, forceMathWrap = true),
                    MathKey("vec", "\\vec{}", R.string.chat_math_key_vec, forceMathWrap = true),
                    MathKey(
                        "[M]",
                        "\\begin{pmatrix} & \\\\ & \\end{pmatrix}",
                        R.string.chat_math_key_matrix,
                        forceMathWrap = true,
                    ),
                    MathKey(
                        "{..",
                        "\\begin{cases} \\\\ \\end{cases}",
                        R.string.chat_math_key_cases,
                        forceMathWrap = true,
                    ),
                    MathKey(
                        "=",
                        "\\begin{aligned} &= \\\\ &= \\end{aligned}",
                        R.string.chat_math_key_aligned,
                        forceMathWrap = true,
                    ),
                ),
            MathCategory.FUNCTIONS to
                listOf(
                    MathKey("sin", "\\sin", R.string.chat_math_key_sin, unicodeInsert = "sin("),
                    MathKey("cos", "\\cos", R.string.chat_math_key_cos, unicodeInsert = "cos("),
                    MathKey("tan", "\\tan", R.string.chat_math_key_tan, unicodeInsert = "tan("),
                    MathKey("log", "\\log", R.string.chat_math_key_log, unicodeInsert = "log("),
                    MathKey("ln", "\\ln", R.string.chat_math_key_ln, unicodeInsert = "ln("),
                    MathKey("exp", "\\exp", R.string.chat_math_key_exp, unicodeInsert = "exp("),
                    MathKey("ℝ", "\\mathbb{R}", R.string.chat_math_key_reals, unicodeInsert = "ℝ"),
                    MathKey("ℤ", "\\mathbb{Z}", R.string.chat_math_key_integers, unicodeInsert = "ℤ"),
                    MathKey("ℕ", "\\mathbb{N}", R.string.chat_math_key_naturals, unicodeInsert = "ℕ"),
                ),
        )

    val allKeys: List<MathKey> by lazy { keysByCategory.values.flatten() }
}

internal object MathPaletteEditor {
    private val envStartRegex = Regex("""\\begin\{[^}]+\}\s*""")

    private enum class DelimKind {
        INLINE_DOLLAR,
        DISPLAY_DOLLAR,
        PAREN,
        BRACKET,
    }

    private data class MathBlockSpan(
        val outerStart: Int,
        val innerStart: Int,
        val innerEnd: Int,
        val outerEnd: Int,
        val kind: DelimKind,
    )

    private fun scanMathSpans(
        text: String,
        caret: Int = -1,
    ): List<MathBlockSpan> {
        val spans = mutableListOf<MathBlockSpan>()
        var openKind: DelimKind? = null
        var outerStart = -1
        var innerStart = -1
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '\\' && i + 1 < text.length) {
                val next = text[i + 1]
                when {
                    next == '\\' || next == '$' -> {
                        i += 2
                        continue
                    }

                    next == '(' && openKind == null -> {
                        openKind = DelimKind.PAREN
                        outerStart = i
                        innerStart = i + 2
                        i += 2
                        continue
                    }

                    next == ')' && openKind == DelimKind.PAREN -> {
                        spans += MathBlockSpan(outerStart, innerStart, i, i + 2, DelimKind.PAREN)
                        openKind = null
                        i += 2
                        continue
                    }

                    next == '[' && openKind == null -> {
                        openKind = DelimKind.BRACKET
                        outerStart = i
                        innerStart = i + 2
                        i += 2
                        continue
                    }

                    next == ']' && openKind == DelimKind.BRACKET -> {
                        spans += MathBlockSpan(outerStart, innerStart, i, i + 2, DelimKind.BRACKET)
                        openKind = null
                        i += 2
                        continue
                    }

                    else -> {
                        i += 1
                        continue
                    }
                }
            }
            if (ch == '$') {
                val isDouble = i + 1 < text.length && text[i + 1] == '$' && caret != i + 1
                when (openKind) {
                    null -> {
                        openKind = if (isDouble) DelimKind.DISPLAY_DOLLAR else DelimKind.INLINE_DOLLAR
                        outerStart = i
                        innerStart = i + if (isDouble) 2 else 1
                        i = innerStart
                    }

                    DelimKind.DISPLAY_DOLLAR -> {
                        if (isDouble) {
                            spans += MathBlockSpan(outerStart, innerStart, i, i + 2, DelimKind.DISPLAY_DOLLAR)
                            openKind = null
                            i += 2
                        } else {
                            i += 1
                        }
                    }

                    DelimKind.INLINE_DOLLAR -> {
                        spans += MathBlockSpan(outerStart, innerStart, i, i + 1, DelimKind.INLINE_DOLLAR)
                        openKind = null
                        i += 1
                    }

                    else -> {
                        i += 1
                    }
                }
                continue
            }
            i += 1
        }
        if (openKind != null && innerStart >= 0) {
            spans += MathBlockSpan(outerStart, innerStart, text.length, text.length, openKind)
        }
        return spans
    }

    fun isInsideMath(
        text: String,
        caret: Int,
    ): Boolean {
        val pos = caret.coerceIn(0, text.length)
        return scanMathSpans(text, pos).any { pos in it.innerStart..it.innerEnd }
    }

    fun activeMathSpan(
        text: String,
        caret: Int,
    ): String? {
        val pos = caret.coerceIn(0, text.length)
        val span =
            scanMathSpans(text, pos).firstOrNull {
                it.outerEnd > it.innerEnd && pos in it.innerStart..it.innerEnd
            } ?: return null
        return text.substring(span.innerStart, span.innerEnd).trim().ifEmpty { null }
    }

    private fun endsWithLatexCommand(prefix: String): Boolean {
        if (prefix.isEmpty() || !prefix.last().isLetter()) return false
        var idx = prefix.length - 1
        while (idx >= 0 && prefix[idx].isLetter()) idx--
        if (idx < 0 || prefix[idx] != '\\') return false
        var backslashes = 0
        while (idx >= 0 && prefix[idx] == '\\') {
            backslashes++
            idx--
        }
        return backslashes % 2 == 1
    }

    private fun templateCaretOffset(body: String): Int {
        val braces = body.indexOf("{}")
        if (braces >= 0) return braces + 1
        if (body == "\\left|\\right|") return "\\left|".length
        val envMatch = envStartRegex.find(body)
        if (envMatch != null && envMatch.range.first == 0) {
            return envMatch.range.last + 1
        }
        return body.length
    }

    fun insertKey(
        value: TextFieldValue,
        key: MathKey,
    ): TextFieldValue {
        val start = value.selection.min.coerceIn(0, value.text.length)
        val end = value.selection.max.coerceIn(start, value.text.length)
        val selected = value.text.substring(start, end)
        val insideMath = isInsideMath(value.text, start)

        if (key.isRaw) {
            val updated = value.text.take(start) + key.insert + value.text.substring(end)
            return TextFieldValue(updated, TextRange(start + key.insert.length))
        }

        if (!insideMath && !key.forceMathWrap) {
            val updated = value.text.take(start) + key.unicodeInsert + value.text.substring(end)
            return TextFieldValue(updated, TextRange(start + key.unicodeInsert.length))
        }

        val raw = key.insert
        val (body, caretInBody) =
            if (selected.isNotEmpty() && key.forceMathWrap) {
                val firstBraces = raw.indexOf("{}")
                when {
                    firstBraces >= 0 -> {
                        val filled =
                            raw.take(firstBraces) +
                                "{$selected}" +
                                raw.substring(firstBraces + 2)
                        val secondBraces = filled.indexOf("{}", firstBraces + selected.length + 2)
                        val offset =
                            if (secondBraces >= 0) {
                                secondBraces + 1
                            } else {
                                firstBraces + selected.length + 2
                            }
                        filled to offset
                    }

                    raw == "\\left|\\right|" -> {
                        val wrapped = "\\left|$selected\\right|"
                        wrapped to wrapped.length
                    }

                    else -> {
                        val envMatch = envStartRegex.find(raw)
                        if (envMatch != null && envMatch.range.first == 0) {
                            val headEnd = envMatch.range.last + 1
                            val filled = raw.take(headEnd) + selected + raw.substring(headEnd)
                            filled to (headEnd + selected.length)
                        } else {
                            raw to templateCaretOffset(raw)
                        }
                    }
                }
            } else {
                raw to templateCaretOffset(raw)
            }

        val prefix = value.text.take(start)
        val suffix = value.text.substring(end)
        val wrap = !insideMath && key.forceMathWrap

        val leadSpace =
            if (insideMath &&
                endsWithLatexCommand(prefix) &&
                (body.firstOrNull()?.isLetter() == true || body.startsWith("\\"))
            ) {
                " "
            } else {
                ""
            }
        val trailSpace =
            if (insideMath &&
                caretInBody == body.length &&
                body.startsWith("\\") &&
                body.lastOrNull()?.isLetter() == true &&
                suffix.firstOrNull()?.isLetter() == true
            ) {
                " "
            } else {
                ""
            }

        val core = if (wrap) "$$body$" else "$leadSpace$body$trailSpace"
        val caretShift = if (wrap) 1 else leadSpace.length
        val updated = prefix + core + suffix
        return TextFieldValue(updated, TextRange(start + caretShift + caretInBody))
    }

    fun toggleMathDelimiters(value: TextFieldValue): TextFieldValue {
        val text = value.text
        val start = value.selection.min.coerceIn(0, text.length)
        val end = value.selection.max.coerceIn(start, text.length)
        if (start != end && !isInsideMath(text, start)) {
            val selected = text.substring(start, end)
            val wrapped = "$$selected$"
            val updated = text.take(start) + wrapped + text.substring(end)
            return TextFieldValue(updated, TextRange(start + wrapped.length))
        }
        val span =
            scanMathSpans(text, start).firstOrNull { start in it.innerStart..it.innerEnd }
        if (span != null) {
            if (span.innerStart == span.innerEnd && span.outerEnd > span.innerEnd) {
                val updated = text.take(span.outerStart) + text.substring(span.outerEnd)
                return TextFieldValue(updated, TextRange(span.outerStart))
            }
            return value.copy(selection = TextRange(span.outerEnd.coerceIn(0, text.length)))
        }
        val updated = text.take(start) + "$$" + text.substring(end)
        return TextFieldValue(updated, TextRange(start + 1))
    }

    fun moveCaret(
        value: TextFieldValue,
        delta: Int,
    ): TextFieldValue {
        val text = value.text
        val cur = value.selection.end.coerceIn(0, text.length)
        val target =
            if (delta < 0 && cur > 0) {
                val prevCp = Character.codePointBefore(text, cur)
                (cur - Character.charCount(prevCp)).coerceAtLeast(0)
            } else if (delta > 0 && cur < text.length) {
                val nextCp = Character.codePointAt(text, cur)
                (cur + Character.charCount(nextCp)).coerceAtMost(text.length)
            } else {
                cur
            }
        return value.copy(selection = TextRange(target))
    }

    fun jumpNextSlot(value: TextFieldValue): TextFieldValue {
        val text = value.text
        val cur = value.selection.end.coerceIn(0, text.length)
        val candidates = mutableListOf<Pair<Int, Int>>()

        val closeIdx = text.indexOf('}', cur)
        if (closeIdx >= 0) {
            var pos = closeIdx + 1
            if (pos < text.length && text[pos] == '{') {
                pos++
            } else if (pos < text.length && text[pos] == '$' && isInsideMath(text, pos)) {
                pos += if (pos + 1 < text.length && text[pos + 1] == '$') 2 else 1
            }
            candidates += closeIdx to pos
        }

        val rightIdx = text.indexOf("\\right|", cur)
        if (rightIdx >= 0) {
            var pos = rightIdx + "\\right|".length
            if (pos < text.length && text[pos] == '$' && isInsideMath(text, pos)) {
                pos += if (pos + 1 < text.length && text[pos + 1] == '$') 2 else 1
            }
            candidates += rightIdx to pos
        }

        val ampIdx = text.indexOf('&', cur)
        if (ampIdx >= 0) {
            var pos = ampIdx + 1
            if (pos < text.length && text[pos] == '=') pos++
            if (pos < text.length && text[pos] == ' ') pos++
            candidates += ampIdx to pos
        }

        val rowBreakIdx = text.indexOf("\\\\", cur)
        if (rowBreakIdx >= 0) {
            var pos = rowBreakIdx + 2
            if (pos < text.length && text[pos] == ' ') pos++
            candidates += rowBreakIdx to pos
        }

        val openIdx = text.indexOf('{', cur)
        if (openIdx >= 0) {
            candidates += openIdx to (openIdx + 1)
        }

        val span = scanMathSpans(text, cur).firstOrNull { cur in it.innerStart..it.innerEnd }
        if (span != null && span.outerEnd > span.innerEnd) {
            candidates += span.innerEnd to span.outerEnd
        }

        val best = candidates.minByOrNull { it.first }?.second ?: text.length
        val target = if (best <= cur && cur < text.length) text.length else best
        return value.copy(selection = TextRange(target.coerceIn(0, text.length)))
    }

    fun backspace(value: TextFieldValue): TextFieldValue {
        val text = value.text
        val start = value.selection.min.coerceIn(0, text.length)
        val end = value.selection.max.coerceIn(start, text.length)
        if (start != end) {
            return TextFieldValue(text.take(start) + text.substring(end), TextRange(start))
        }
        if (start == 0) return value
        val prevCp = Character.codePointBefore(text, start)
        val deleteFrom = (start - Character.charCount(prevCp)).coerceAtLeast(0)
        return TextFieldValue(text.take(deleteFrom) + text.substring(start), TextRange(deleteFrom))
    }

    fun windowedPreview(
        text: String,
        caret: Int,
        maxChars: Int = 28,
    ): String {
        val limit = maxChars.coerceAtLeast(3)
        val safeCaret = caret.coerceIn(0, text.length)
        val withCursor = text.take(safeCaret) + "|" + text.substring(safeCaret)
        if (withCursor.length <= limit) return withCursor
        val half = limit / 2
        val approxStart = (safeCaret - half).coerceIn(0, (withCursor.length - limit).coerceAtLeast(0))
        val approxEnd = (approxStart + limit).coerceAtMost(withCursor.length)
        val prefixLen = if (approxStart > 0) 1 else 0
        val suffixLen = if (approxEnd < withCursor.length) 1 else 0
        val contentBudget = (limit - prefixLen - suffixLen).coerceAtLeast(1)
        val winStart = (safeCaret - contentBudget / 2).coerceIn(0, (withCursor.length - contentBudget).coerceAtLeast(0))
        val winEnd = (winStart + contentBudget).coerceAtMost(withCursor.length)
        val prefix = if (winStart > 0) "…" else ""
        val suffix = if (winEnd < withCursor.length) "…" else ""
        return prefix + withCursor.substring(winStart, winEnd) + suffix
    }
}

internal class MathUndoStack(
    private val maxDepth: Int = 20,
) {
    private val history = ArrayDeque<TextFieldValue>()
    private var sizeState by mutableIntStateOf(0)

    val canUndo: Boolean get() = sizeState > 0

    fun push(snapshot: TextFieldValue) {
        if (history.lastOrNull() == snapshot) return
        if (history.size >= maxDepth) history.removeFirst()
        history.addLast(snapshot)
        sizeState = history.size
    }

    fun pop(): TextFieldValue? {
        if (history.isEmpty()) return null
        val popped = history.removeLast()
        sizeState = history.size
        return popped
    }

    fun clear() {
        history.clear()
        sizeState = 0
    }
}
