package com.nirowear.chat

import androidx.annotation.StringRes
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
                    MathKey("a/b", "\\frac{}{}", R.string.chat_math_key_frac),
                    MathKey("√x", "\\sqrt{}", R.string.chat_math_key_sqrt),
                    MathKey("xⁿ", "^{}", R.string.chat_math_key_sup),
                    MathKey("xₙ", "_{}", R.string.chat_math_key_sub),
                    MathKey("|x|", "\\left|\\right|", R.string.chat_math_key_abs),
                    MathKey("∑", "\\sum_{}^{}", R.string.chat_math_key_sum),
                    MathKey("∫", "\\int_{}^{}", R.string.chat_math_key_int),
                    MathKey("lim", "\\lim_{}", R.string.chat_math_key_lim),
                    MathKey("vec", "\\vec{}", R.string.chat_math_key_vec),
                    MathKey("[M]", "\\begin{pmatrix} & \\\\ & \\end{pmatrix}", R.string.chat_math_key_matrix),
                    MathKey("{..", "\\begin{cases} \\\\ \\end{cases}", R.string.chat_math_key_cases),
                    MathKey("=", "\\begin{aligned} &= \\\\ &= \\end{aligned}", R.string.chat_math_key_aligned),
                ),
            MathCategory.FUNCTIONS to
                listOf(
                    MathKey("sin", "\\sin", R.string.chat_math_key_sin),
                    MathKey("cos", "\\cos", R.string.chat_math_key_cos),
                    MathKey("tan", "\\tan", R.string.chat_math_key_tan),
                    MathKey("log", "\\log", R.string.chat_math_key_log),
                    MathKey("ln", "\\ln", R.string.chat_math_key_ln),
                    MathKey("exp", "\\exp", R.string.chat_math_key_exp),
                    MathKey("ℝ", "\\mathbb{R}", R.string.chat_math_key_reals),
                    MathKey("ℤ", "\\mathbb{Z}", R.string.chat_math_key_integers),
                    MathKey("ℕ", "\\mathbb{N}", R.string.chat_math_key_naturals),
                ),
        )

    val allKeys: List<MathKey> by lazy { keysByCategory.values.flatten() }
}

internal object MathPaletteEditor {
    fun isInsideMath(
        text: String,
        caret: Int,
    ): Boolean {
        val limit = caret.coerceIn(0, text.length)
        var inInlineDollar = false
        var inDisplayDollar = false
        var parenDepth = 0
        var bracketDepth = 0
        var i = 0
        while (i < limit) {
            val ch = text[i]
            if (ch == '\\' && i + 1 < limit) {
                when (text[i + 1]) {
                    '\\' -> {
                        i += 2
                    }

                    '$' -> {
                        i += 2
                    }

                    '(' -> {
                        parenDepth++
                        i += 2
                    }

                    ')' -> {
                        if (parenDepth > 0) parenDepth--
                        i += 2
                    }

                    '[' -> {
                        bracketDepth++
                        i += 2
                    }

                    ']' -> {
                        if (bracketDepth > 0) bracketDepth--
                        i += 2
                    }

                    else -> {
                        i += 1
                    }
                }
                continue
            }
            if (ch == '$') {
                if (i + 1 < limit && text[i + 1] == '$') {
                    inDisplayDollar = !inDisplayDollar
                    i += 2
                } else {
                    inInlineDollar = !inInlineDollar
                    i += 1
                }
                continue
            }
            i += 1
        }
        return inInlineDollar || inDisplayDollar || parenDepth > 0 || bracketDepth > 0
    }

    fun insertKey(
        value: TextFieldValue,
        key: MathKey,
    ): TextFieldValue {
        val start = value.selection.min.coerceIn(0, value.text.length)
        val end = value.selection.max.coerceIn(start, value.text.length)
        val wrap = !key.isRaw && !isInsideMath(value.text, start)
        val inserted = if (wrap) "$${key.insert}$" else key.insert
        val updatedText = value.text.take(start) + inserted + value.text.substring(end)
        val slot = inserted.indexOf("{}")
        val newCaret =
            when {
                slot >= 0 -> start + slot + 1
                wrap -> start + inserted.length - 1
                else -> start + inserted.length
            }
        return TextFieldValue(updatedText, TextRange(newCaret))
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
        val nextClose = text.indexOf('}', cur)
        val target =
            if (nextClose >= 0) {
                var pos = nextClose + 1
                if (pos < text.length && text[pos] == '{') {
                    pos++
                } else if (pos < text.length && text[pos] == '$' && isInsideMath(text, pos)) {
                    pos++
                }
                pos
            } else {
                val nextOpen = text.indexOf('{', cur)
                when {
                    nextOpen >= 0 -> {
                        nextOpen + 1
                    }

                    cur < text.length && text[cur] == '$' && isInsideMath(text, cur) -> {
                        cur + 1
                    }

                    else -> {
                        text.length
                    }
                }
            }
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
}

internal class MathUndoStack(
    private val maxDepth: Int = 20,
) {
    private val history = ArrayDeque<TextFieldValue>()

    val canUndo: Boolean get() = history.isNotEmpty()

    fun push(snapshot: TextFieldValue) {
        if (history.lastOrNull() == snapshot) return
        if (history.size >= maxDepth) history.removeFirst()
        history.addLast(snapshot)
    }

    fun pop(): TextFieldValue? = if (history.isEmpty()) null else history.removeLast()

    fun clear() {
        history.clear()
    }
}
