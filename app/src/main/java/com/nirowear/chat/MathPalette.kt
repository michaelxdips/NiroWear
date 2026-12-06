package com.nirowear.chat

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.nirowear.R
import com.nirowear.renderer.MathDelimKind
import com.nirowear.renderer.MathSpan
import com.nirowear.renderer.MathSpanScanner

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
    val id: String = label,
    val secondary: MathKey? = null,
)

internal data class PreviewWindow(
    val prefixEllipsis: Boolean,
    val beforeCaret: String,
    val afterCaret: String,
    val suffixEllipsis: Boolean,
) {
    fun render(caretMarker: String = "|"): String =
        buildString {
            if (prefixEllipsis) append('…')
            append(beforeCaret)
            append(caretMarker)
            append(afterCaret)
            if (suffixEllipsis) append('…')
        }
}

internal object MathPalette {
    val keysByCategory: Map<MathCategory, List<MathKey>> =
        linkedMapOf(
            MathCategory.KEYPAD to
                listOf(
                    // Page 1 (15 zero-scroll keys: 1..0 + +-=()) with hold secondaries for 1-gesture CS/math symbols
                    MathKey(
                        "1",
                        "1",
                        R.string.chat_math_key_1,
                        isRaw = true,
                        id = "1",
                        secondary = MathKey("!", "!", R.string.chat_math_key_bang, isRaw = true, id = "sec_bang"),
                    ),
                    MathKey(
                        "2",
                        "2",
                        R.string.chat_math_key_2,
                        isRaw = true,
                        id = "2",
                        secondary = MathKey(".", ".", R.string.chat_math_key_dot, isRaw = true, id = "sec_dot"),
                    ),
                    MathKey(
                        "3",
                        "3",
                        R.string.chat_math_key_3,
                        isRaw = true,
                        id = "3",
                        secondary = MathKey(",", ",", R.string.chat_math_key_comma, isRaw = true, id = "sec_comma"),
                    ),
                    MathKey(
                        "4",
                        "4",
                        R.string.chat_math_key_4,
                        isRaw = true,
                        id = "4",
                        secondary = MathKey("<", "<", R.string.chat_math_key_lt, isRaw = true, id = "sec_lt"),
                    ),
                    MathKey(
                        "5",
                        "5",
                        R.string.chat_math_key_5,
                        isRaw = true,
                        id = "5",
                        secondary = MathKey(">", ">", R.string.chat_math_key_gt, isRaw = true, id = "sec_gt"),
                    ),
                    MathKey(
                        "6",
                        "6",
                        R.string.chat_math_key_6,
                        isRaw = true,
                        id = "6",
                        secondary =
                            MathKey(
                                "^",
                                "^{}",
                                R.string.chat_math_key_sup,
                                forceMathWrap = true,
                                id = "sec_sup",
                            ),
                    ),
                    MathKey(
                        "7",
                        "7",
                        R.string.chat_math_key_7,
                        isRaw = true,
                        id = "7",
                        secondary = MathKey("|", "|", R.string.chat_math_key_pipe, isRaw = true, id = "sec_pipe"),
                    ),
                    MathKey(
                        "8",
                        "8",
                        R.string.chat_math_key_8,
                        isRaw = true,
                        id = "8",
                        secondary = MathKey("*", "*", R.string.chat_math_key_star, isRaw = true, id = "sec_star"),
                    ),
                    MathKey(
                        "9",
                        "9",
                        R.string.chat_math_key_9,
                        isRaw = true,
                        id = "9",
                        secondary =
                            MathKey(
                                "{",
                                "\\{",
                                R.string.chat_math_key_lbrace,
                                unicodeInsert = "{",
                                id = "sec_lbrace",
                            ),
                    ),
                    MathKey(
                        "0",
                        "0",
                        R.string.chat_math_key_0,
                        isRaw = true,
                        id = "0",
                        secondary =
                            MathKey(
                                "}",
                                "\\}",
                                R.string.chat_math_key_rbrace,
                                unicodeInsert = "}",
                                id = "sec_rbrace",
                            ),
                    ),
                    MathKey(
                        "+",
                        "+",
                        R.string.chat_math_key_plus,
                        isRaw = true,
                        id = "plus",
                        secondary = MathKey("±", "\\pm", R.string.chat_math_key_pm, id = "sec_pm"),
                    ),
                    MathKey(
                        "-",
                        "-",
                        R.string.chat_math_key_minus,
                        isRaw = true,
                        id = "minus",
                        secondary =
                            MathKey(
                                "_",
                                "_{}",
                                R.string.chat_math_key_sub,
                                forceMathWrap = true,
                                id = "sec_sub",
                            ),
                    ),
                    MathKey(
                        "=",
                        "=",
                        R.string.chat_math_key_equals,
                        isRaw = true,
                        id = "equals",
                        secondary = MathKey("→", "\\to", R.string.chat_math_key_to, id = "sec_to"),
                    ),
                    MathKey(
                        "(",
                        "(",
                        R.string.chat_math_key_lparen,
                        isRaw = true,
                        id = "lparen",
                        secondary =
                            MathKey(
                                "[",
                                "[",
                                R.string.chat_math_key_lbracket,
                                isRaw = true,
                                id = "sec_lbracket",
                            ),
                    ),
                    MathKey(
                        ")",
                        ")",
                        R.string.chat_math_key_rparen,
                        isRaw = true,
                        id = "rparen",
                        secondary =
                            MathKey(
                                "]",
                                "]",
                                R.string.chat_math_key_rbracket,
                                isRaw = true,
                                id = "sec_rbracket",
                            ),
                    ),
                    // Row 4 (1st scrolled row): 1-tap CS/math essentials
                    MathKey("*", "*", R.string.chat_math_key_star, isRaw = true, id = "star"),
                    MathKey("/", "/", R.string.chat_math_key_slash, isRaw = true, id = "slash"),
                    MathKey(
                        "^",
                        "^",
                        R.string.chat_math_key_caret,
                        isRaw = true,
                        id = "caret",
                        secondary =
                            MathKey(
                                "^",
                                "^{}",
                                R.string.chat_math_key_sup,
                                forceMathWrap = true,
                                id = "sec_caret_wrap",
                            ),
                    ),
                    MathKey(
                        "_",
                        "_",
                        R.string.chat_math_key_underscore,
                        isRaw = true,
                        id = "underscore",
                        secondary =
                            MathKey(
                                "_",
                                "_{}",
                                R.string.chat_math_key_sub,
                                forceMathWrap = true,
                                id = "sec_sub_wrap",
                            ),
                    ),
                    MathKey("|", "|", R.string.chat_math_key_pipe, isRaw = true, id = "pipe"),
                    // Row 5 (2nd scrolled row): Quick math variables (with i/j/k/q/z hold secondaries)
                    MathKey(
                        "x",
                        "x",
                        R.string.chat_math_key_var_x,
                        isRaw = true,
                        id = "var_x",
                        secondary = MathKey("i", "i", R.string.chat_math_key_var_x, isRaw = true, id = "sec_var_i"),
                    ),
                    MathKey(
                        "y",
                        "y",
                        R.string.chat_math_key_var_y,
                        isRaw = true,
                        id = "var_y",
                        secondary = MathKey("j", "j", R.string.chat_math_key_var_y, isRaw = true, id = "sec_var_j"),
                    ),
                    MathKey(
                        "n",
                        "n",
                        R.string.chat_math_key_var_n,
                        isRaw = true,
                        id = "var_n",
                        secondary = MathKey("k", "k", R.string.chat_math_key_var_n, isRaw = true, id = "sec_var_k"),
                    ),
                    MathKey(
                        "a",
                        "a",
                        R.string.chat_math_key_var_a,
                        isRaw = true,
                        id = "var_a",
                        secondary = MathKey("q", "q", R.string.chat_math_key_var_a, isRaw = true, id = "sec_var_q"),
                    ),
                    MathKey(
                        "b",
                        "b",
                        R.string.chat_math_key_var_b,
                        isRaw = true,
                        id = "var_b",
                        secondary = MathKey("z", "z", R.string.chat_math_key_var_b, isRaw = true, id = "sec_var_z"),
                    ),
                    // Rows 6-8: remaining F6 punctuation/delimiters
                    MathKey(".", ".", R.string.chat_math_key_dot, isRaw = true, id = "dot"),
                    MathKey(",", ",", R.string.chat_math_key_comma, isRaw = true, id = "comma"),
                    MathKey("<", "<", R.string.chat_math_key_lt, isRaw = true, id = "lt"),
                    MathKey(">", ">", R.string.chat_math_key_gt, isRaw = true, id = "gt"),
                    MathKey(":", ":", R.string.chat_math_key_colon, isRaw = true, id = "colon"),
                    MathKey("[", "[", R.string.chat_math_key_lbracket, isRaw = true, id = "lbracket"),
                    MathKey("]", "]", R.string.chat_math_key_rbracket, isRaw = true, id = "rbracket"),
                    MathKey("{", "\\{", R.string.chat_math_key_lbrace, unicodeInsert = "{", id = "lbrace"),
                    MathKey("}", "\\}", R.string.chat_math_key_rbrace, unicodeInsert = "}", id = "rbrace"),
                    MathKey(";", ";", R.string.chat_math_key_semicolon, isRaw = true, id = "semicolon"),
                    MathKey("$", "$", R.string.chat_math_key_dollar, isRaw = true, id = "dollar"),
                    MathKey("%", "\\%", R.string.chat_math_key_percent, unicodeInsert = "%", id = "percent"),
                    MathKey("!", "!", R.string.chat_math_key_bang, isRaw = true, id = "bang"),
                ),
            MathCategory.GREEK to
                listOf(
                    MathKey("α", "\\alpha", R.string.chat_math_key_alpha, id = "alpha"),
                    MathKey("β", "\\beta", R.string.chat_math_key_beta, id = "beta"),
                    MathKey("γ", "\\gamma", R.string.chat_math_key_gamma, id = "gamma"),
                    MathKey("δ", "\\delta", R.string.chat_math_key_delta, id = "delta"),
                    MathKey(
                        "ε",
                        "\\varepsilon",
                        R.string.chat_math_key_varepsilon,
                        unicodeInsert = "ε",
                        id = "varepsilon",
                    ),
                    MathKey("ϵ", "\\epsilon", R.string.chat_math_key_epsilon, unicodeInsert = "ϵ", id = "epsilon"),
                    MathKey("ζ", "\\zeta", R.string.chat_math_key_zeta, id = "zeta"),
                    MathKey("η", "\\eta", R.string.chat_math_key_eta, id = "eta"),
                    MathKey("θ", "\\theta", R.string.chat_math_key_theta, id = "theta"),
                    MathKey("ι", "\\iota", R.string.chat_math_key_iota, id = "iota"),
                    MathKey("κ", "\\kappa", R.string.chat_math_key_kappa, id = "kappa"),
                    MathKey("λ", "\\lambda", R.string.chat_math_key_lambda, id = "lambda"),
                    MathKey("μ", "\\mu", R.string.chat_math_key_mu, id = "mu"),
                    MathKey("ν", "\\nu", R.string.chat_math_key_nu, id = "nu"),
                    MathKey("ξ", "\\xi", R.string.chat_math_key_xi, id = "xi"),
                    MathKey("π", "\\pi", R.string.chat_math_key_pi, id = "pi"),
                    MathKey("ρ", "\\rho", R.string.chat_math_key_rho, id = "rho"),
                    MathKey("σ", "\\sigma", R.string.chat_math_key_sigma, id = "sigma"),
                    MathKey("τ", "\\tau", R.string.chat_math_key_tau, id = "tau"),
                    MathKey("φ", "\\phi", R.string.chat_math_key_phi, id = "phi"),
                    MathKey("χ", "\\chi", R.string.chat_math_key_chi, id = "chi"),
                    MathKey("ψ", "\\psi", R.string.chat_math_key_psi, id = "psi"),
                    MathKey("ω", "\\omega", R.string.chat_math_key_omega, id = "omega"),
                    MathKey("Γ", "\\Gamma", R.string.chat_math_key_cap_gamma, id = "cap_gamma"),
                    MathKey("Δ", "\\Delta", R.string.chat_math_key_cap_delta, id = "cap_delta"),
                    MathKey("Θ", "\\Theta", R.string.chat_math_key_cap_theta, id = "cap_theta"),
                    MathKey("Λ", "\\Lambda", R.string.chat_math_key_cap_lambda, id = "cap_lambda"),
                    MathKey("Π", "\\Pi", R.string.chat_math_key_cap_pi, id = "cap_pi"),
                    MathKey("Σ", "\\Sigma", R.string.chat_math_key_cap_sigma, id = "cap_sigma"),
                    MathKey("Φ", "\\Phi", R.string.chat_math_key_cap_phi, id = "cap_phi"),
                    MathKey("Ψ", "\\Psi", R.string.chat_math_key_cap_psi, id = "cap_psi"),
                    MathKey("Ω", "\\Omega", R.string.chat_math_key_cap_omega, id = "cap_omega"),
                ),
            MathCategory.OPERATORS to
                listOf(
                    MathKey("±", "\\pm", R.string.chat_math_key_pm, id = "pm"),
                    MathKey("∓", "\\mp", R.string.chat_math_key_mp, id = "mp"),
                    MathKey("×", "\\times", R.string.chat_math_key_times, id = "times"),
                    MathKey("÷", "\\div", R.string.chat_math_key_div, id = "div"),
                    MathKey("·", "\\cdot", R.string.chat_math_key_cdot, id = "cdot"),
                    MathKey("∘", "\\circ", R.string.chat_math_key_circ, id = "circ"),
                    MathKey("∞", "\\infty", R.string.chat_math_key_infty, id = "infty"),
                    MathKey("∂", "\\partial", R.string.chat_math_key_partial, id = "partial"),
                    MathKey("∇", "\\nabla", R.string.chat_math_key_nabla, id = "nabla"),
                    MathKey("∗", "\\ast", R.string.chat_math_key_ast, unicodeInsert = "*", id = "ast"),
                    MathKey("⋆", "\\star", R.string.chat_math_key_star_op, unicodeInsert = "⋆", id = "star_op"),
                ),
            MathCategory.RELATIONS to
                listOf(
                    MathKey("≠", "\\neq", R.string.chat_math_key_neq, id = "neq"),
                    MathKey("≈", "\\approx", R.string.chat_math_key_approx, id = "approx"),
                    MathKey("≡", "\\equiv", R.string.chat_math_key_equiv, id = "equiv"),
                    MathKey("≤", "\\leq", R.string.chat_math_key_leq, id = "leq"),
                    MathKey("≥", "\\geq", R.string.chat_math_key_geq, id = "geq"),
                    MathKey("≪", "\\ll", R.string.chat_math_key_ll, id = "ll"),
                    MathKey("≫", "\\gg", R.string.chat_math_key_gg, id = "gg"),
                    MathKey("∝", "\\propto", R.string.chat_math_key_propto, id = "propto"),
                    MathKey("∼", "\\sim", R.string.chat_math_key_sim, id = "sim"),
                ),
            MathCategory.LOGIC_SETS to
                listOf(
                    MathKey("∈", "\\in", R.string.chat_math_key_in, id = "in"),
                    MathKey("∉", "\\notin", R.string.chat_math_key_notin, id = "notin"),
                    MathKey("⊂", "\\subset", R.string.chat_math_key_subset, id = "subset"),
                    MathKey("⊆", "\\subseteq", R.string.chat_math_key_subseteq, id = "subseteq"),
                    MathKey("∪", "\\cup", R.string.chat_math_key_cup, id = "cup"),
                    MathKey("∩", "\\cap", R.string.chat_math_key_cap, id = "cap"),
                    MathKey("∅", "\\emptyset", R.string.chat_math_key_emptyset, id = "emptyset"),
                    MathKey("∀", "\\forall", R.string.chat_math_key_forall, id = "forall"),
                    MathKey("∃", "\\exists", R.string.chat_math_key_exists, id = "exists"),
                    MathKey("¬", "\\neg", R.string.chat_math_key_neg, id = "neg"),
                    MathKey("∧", "\\land", R.string.chat_math_key_land, id = "land"),
                    MathKey("∨", "\\lor", R.string.chat_math_key_lor, id = "lor"),
                    MathKey("∴", "\\therefore", R.string.chat_math_key_therefore, id = "therefore"),
                    MathKey("⊢", "\\vdash", R.string.chat_math_key_vdash, id = "vdash"),
                    MathKey("⊨", "\\models", R.string.chat_math_key_models, id = "models"),
                    MathKey("∖", "\\setminus", R.string.chat_math_key_setminus, id = "setminus"),
                ),
            MathCategory.ARROWS to
                listOf(
                    MathKey("→", "\\to", R.string.chat_math_key_to, id = "to"),
                    MathKey("←", "\\leftarrow", R.string.chat_math_key_leftarrow, id = "leftarrow"),
                    MathKey("↔", "\\leftrightarrow", R.string.chat_math_key_leftrightarrow, id = "leftrightarrow"),
                    MathKey("⇒", "\\Rightarrow", R.string.chat_math_key_implies, id = "implies"),
                    MathKey("⇐", "\\Leftarrow", R.string.chat_math_key_impliedby, id = "impliedby"),
                    MathKey("⇔", "\\Leftrightarrow", R.string.chat_math_key_iff, id = "iff"),
                    MathKey("↦", "\\mapsto", R.string.chat_math_key_mapsto, id = "mapsto"),
                    MathKey("↑", "\\uparrow", R.string.chat_math_key_uparrow, id = "uparrow"),
                    MathKey("↓", "\\downarrow", R.string.chat_math_key_downarrow, id = "downarrow"),
                ),
            MathCategory.STRUCTURES to
                listOf(
                    MathKey("a/b", "\\frac{}{}", R.string.chat_math_key_frac, forceMathWrap = true, id = "frac"),
                    MathKey("√x", "\\sqrt{}", R.string.chat_math_key_sqrt, forceMathWrap = true, id = "sqrt"),
                    MathKey("xⁿ", "^{}", R.string.chat_math_key_sup, forceMathWrap = true, id = "sup"),
                    MathKey("xₙ", "_{}", R.string.chat_math_key_sub, forceMathWrap = true, id = "sub"),
                    MathKey("|x|", "\\left|\\right|", R.string.chat_math_key_abs, forceMathWrap = true, id = "abs"),
                    MathKey("∑", "\\sum_{}^{}", R.string.chat_math_key_sum, forceMathWrap = true, id = "sum"),
                    MathKey("∏", "\\prod_{}^{}", R.string.chat_math_key_prod, forceMathWrap = true, id = "prod"),
                    MathKey("∫", "\\int_{}^{}", R.string.chat_math_key_int, forceMathWrap = true, id = "int"),
                    MathKey("∮", "\\oint_{}", R.string.chat_math_key_oint, forceMathWrap = true, id = "oint"),
                    MathKey("lim", "\\lim_{}", R.string.chat_math_key_lim, forceMathWrap = true, id = "lim"),
                    MathKey("nCr", "\\binom{}{}", R.string.chat_math_key_binom, forceMathWrap = true, id = "binom"),
                    MathKey("vec", "\\vec{}", R.string.chat_math_key_vec, forceMathWrap = true, id = "vec"),
                    MathKey("x̄", "\\bar{}", R.string.chat_math_key_bar, forceMathWrap = true, id = "bar"),
                    MathKey("x̂", "\\hat{}", R.string.chat_math_key_hat, forceMathWrap = true, id = "hat"),
                    MathKey(
                        "x̅",
                        "\\overline{}",
                        R.string.chat_math_key_overline,
                        forceMathWrap = true,
                        id = "overline",
                    ),
                    MathKey(
                        "[M]",
                        "\\begin{pmatrix} & \\\\ & \\end{pmatrix}",
                        R.string.chat_math_key_matrix,
                        forceMathWrap = true,
                        id = "matrix",
                    ),
                    MathKey(
                        "{..",
                        "\\begin{cases} \\\\ \\end{cases}",
                        R.string.chat_math_key_cases,
                        forceMathWrap = true,
                        id = "cases",
                    ),
                    MathKey(
                        "=",
                        "\\begin{aligned} &= \\\\ &= \\end{aligned}",
                        R.string.chat_math_key_aligned,
                        forceMathWrap = true,
                        id = "aligned",
                    ),
                    MathKey("⋯", "\\cdots", R.string.chat_math_key_cdots, id = "cdots"),
                    MathKey("…", "\\ldots", R.string.chat_math_key_ldots, id = "ldots"),
                    MathKey("∠", "\\angle", R.string.chat_math_key_angle, id = "angle"),
                ),
            MathCategory.FUNCTIONS to
                listOf(
                    MathKey("sin", "\\sin", R.string.chat_math_key_sin, unicodeInsert = "sin(", id = "sin"),
                    MathKey("cos", "\\cos", R.string.chat_math_key_cos, unicodeInsert = "cos(", id = "cos"),
                    MathKey("tan", "\\tan", R.string.chat_math_key_tan, unicodeInsert = "tan(", id = "tan"),
                    MathKey("log", "\\log", R.string.chat_math_key_log, unicodeInsert = "log(", id = "log"),
                    MathKey("ln", "\\ln", R.string.chat_math_key_ln, unicodeInsert = "ln(", id = "ln"),
                    MathKey("exp", "\\exp", R.string.chat_math_key_exp, unicodeInsert = "exp(", id = "exp"),
                    MathKey("ℝ", "\\mathbb{R}", R.string.chat_math_key_reals, unicodeInsert = "ℝ", id = "reals"),
                    MathKey("ℤ", "\\mathbb{Z}", R.string.chat_math_key_integers, unicodeInsert = "ℤ", id = "integers"),
                    MathKey("ℕ", "\\mathbb{N}", R.string.chat_math_key_naturals, unicodeInsert = "ℕ", id = "naturals"),
                ),
        )

    val allKeys: List<MathKey> by lazy { keysByCategory.values.flatten() }
}

internal object MathPaletteEditor {
    private val envStartRegex = Regex("""\\begin\{[^}]+\}\s*""")
    private val commandNameRegex = Regex("""^\\[a-zA-Z]+""")
    private val knownLatexCommands: Set<String> by lazy {
        (MathPalette.allKeys + MathPalette.allKeys.mapNotNull { it.secondary })
            .mapNotNull { commandNameRegex.find(it.insert)?.value }
            .toSet()
    }

    fun isInsideMath(
        text: String,
        caret: Int,
    ): Boolean = MathSpanScanner.isInsideMath(text, caret, editingMode = true)

    fun activeMathSpan(
        text: String,
        caret: Int,
    ): String? {
        val span = MathSpanScanner.findActiveSpan(text, caret, editingMode = true) ?: return null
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

    private fun latexCommandStart(prefix: String): Int? {
        if (!endsWithLatexCommand(prefix)) return null
        var idx = prefix.length - 1
        while (idx >= 0 && prefix[idx].isLetter()) idx--
        return idx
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

    private fun spanContainingDelimiterCaret(
        spans: List<MathSpan>,
        caret: Int,
    ): Pair<MathSpan, Boolean>? {
        for (span in spans) {
            if (caret in (span.outerStart + 1) until span.innerStart) return span to true
            if (caret in (span.innerEnd + 1) until span.outerEnd) return span to false
        }
        return null
    }

    private fun partiallyCrossedSpan(
        spans: List<MathSpan>,
        start: Int,
        end: Int,
    ): MathSpan? =
        spans.firstOrNull {
            start < it.outerEnd &&
                end > it.outerStart &&
                !(start >= it.innerStart && end <= it.innerEnd) &&
                !(start <= it.outerStart && end >= it.outerEnd)
        }

    private fun makeTrailingBackslashesSafe(text: String): String {
        var backslashes = 0
        var i = text.length - 1
        while (i >= 0 && text[i] == '\\') {
            backslashes++
            i--
        }
        return if (backslashes % 2 == 1) "$text{}" else text
    }

    fun insertKey(
        value: TextFieldValue,
        key: MathKey,
    ): TextFieldValue {
        var start = value.selection.min.coerceIn(0, value.text.length)
        var end = value.selection.max.coerceIn(start, value.text.length)
        val initialSpans = MathSpanScanner.scanSpans(value.text, start)
        if (start == end) {
            val delimHit = spanContainingDelimiterCaret(initialSpans, start)
            if (delimHit != null) {
                val (span, isOpening) = delimHit
                val snapped = if (isOpening) span.innerStart else span.outerEnd
                start = snapped
                end = snapped
            }
        } else if (key.forceMathWrap) {
            partiallyCrossedSpan(initialSpans, start, end)?.let { crossed ->
                val snapped = crossed.outerEnd.coerceIn(0, value.text.length)
                start = snapped
                end = snapped
            }
        }
        val selected =
            if (start < end && key.forceMathWrap) {
                makeTrailingBackslashesSafe(stripUnescapedMathDelimiters(value.text.substring(start, end)).trim())
            } else {
                value.text.substring(start, end)
            }
        val insideMath = isInsideMath(value.text, start)

        if (key.isRaw) {
            val needsSpaceAfterClosedDollar =
                !insideMath &&
                    key.insert.firstOrNull()?.isDigit() == true &&
                    start > 0 &&
                    value.text[start - 1] == '$' &&
                    MathSpanScanner.scanSpans(value.text, editingCaret = null).any {
                        it.kind == MathDelimKind.INLINE_DOLLAR && it.outerEnd == start
                    }
            val needsSpaceAfterCommand =
                if (insideMath && key.insert.length == 1 && key.insert[0].isLetter()) {
                    val prefixText = value.text.take(start)
                    val cmdStart = latexCommandStart(prefixText)
                    if (cmdStart != null) {
                        val cmd = prefixText.substring(cmdStart, start)
                        val extended = cmd + key.insert
                        cmd in knownLatexCommands && knownLatexCommands.none { it.startsWith(extended) }
                    } else {
                        false
                    }
                } else {
                    false
                }
            val insertion =
                if (needsSpaceAfterClosedDollar || needsSpaceAfterCommand) " ${key.insert}" else key.insert
            val updated = value.text.take(start) + insertion + value.text.substring(end)
            return TextFieldValue(updated, TextRange(start + insertion.length))
        }

        if (!insideMath && !key.forceMathWrap) {
            val updated = value.text.take(start) + key.unicodeInsert + value.text.substring(end)
            return TextFieldValue(updated, TextRange(start + key.unicodeInsert.length))
        }

        val raw = key.insert
        val (body, caretInBody) =
            if (selected.isNotEmpty() && key.forceMathWrap) {
                when {
                    raw == "^{}" || raw == "_{}" -> {
                        val filled = "$selected$raw"
                        filled to (selected.length + 2)
                    }

                    raw.indexOf("{}") >= 0 -> {
                        val firstBraces = raw.indexOf("{}")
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
        val spans = MathSpanScanner.scanSpans(text, editingCaret = start)

        if (start != end) {
            // Exact single-span selection unwraps back to plain inner math.
            val exactSpan = spans.firstOrNull { start == it.outerStart && end == it.outerEnd }
            if (exactSpan != null) {
                val inner = text.substring(exactSpan.innerStart, exactSpan.innerEnd)
                val updated = text.take(start) + inner + text.substring(end)
                return TextFieldValue(updated, TextRange(start + inner.length))
            }
            // Selection strictly inside a single span exits to outerEnd.
            val enclosing = spans.firstOrNull { start >= it.innerStart && end <= it.innerEnd }
            if (enclosing != null) {
                return value.copy(selection = TextRange(enclosing.outerEnd.coerceIn(0, text.length)))
            }
            // Partially crossing a span delimiter would corrupt pairing; jump to outerEnd cleanly.
            val crossed = partiallyCrossedSpan(spans, start, end)
            if (crossed != null) {
                return value.copy(selection = TextRange(crossed.outerEnd.coerceIn(0, text.length)))
            }
            val rawSelection = text.substring(start, end)
            val firstContent = rawSelection.indexOfFirst { !it.isWhitespace() }
            if (firstContent < 0) {
                return value.copy(selection = TextRange(end))
            }
            val lastContent = rawSelection.indexOfLast { !it.isWhitespace() } + 1
            val leadWs = rawSelection.substring(0, firstContent)
            val trailWs = rawSelection.substring(lastContent)
            val stripped = stripUnescapedMathDelimiters(rawSelection.substring(firstContent, lastContent)).trim()
            if (stripped.isEmpty()) {
                return value.copy(selection = TextRange(end))
            }
            val core = makeTrailingBackslashesSafe(stripped)
            val multiline = core.contains('\n') || core.contains('\r')
            val delim = if (multiline) "$$" else "$"
            val charBeforeOpen = if (leadWs.isEmpty()) text.getOrNull(start - 1) else leadWs.last()
            val preSep =
                when {
                    multiline && charBeforeOpen != null && !charBeforeOpen.isWhitespace() -> " "
                    !multiline && charBeforeOpen == '$' -> " "
                    else -> ""
                }
            val charAfterClose = if (trailWs.isEmpty()) text.getOrNull(end) else null
            val postSep = if (charAfterClose == '$') " " else ""
            val wrapped = "$leadWs$preSep$delim$core$delim$postSep$trailWs"
            val updated = text.take(start) + wrapped + text.substring(end)
            val endPos = start + leadWs.length + preSep.length + delim.length * 2 + core.length
            return TextFieldValue(updated, TextRange(endPos))
        }

        // Guard 2-char delimiters (\( \)), \[ \], $$) so toggling cannot split them.
        val delimHit = spanContainingDelimiterCaret(spans, start)
        if (delimHit != null) {
            return value.copy(selection = TextRange(delimHit.first.outerEnd.coerceIn(0, text.length)))
        }

        val span = spans.firstOrNull { start in it.innerStart..it.innerEnd }
        if (span != null) {
            if (span.innerStart == span.innerEnd && span.outerEnd > span.innerEnd) {
                val updated = text.take(span.outerStart) + text.substring(span.outerEnd)
                return TextFieldValue(updated, TextRange(span.outerStart))
            }
            return value.copy(selection = TextRange(span.outerEnd.coerceIn(0, text.length)))
        }
        val leadSpace = if (start > 0 && text[start - 1] == '$') " " else ""
        val trailSpace = if (end < text.length && text[end] == '$') " " else ""
        val updated = text.take(start) + leadSpace + "$$" + trailSpace + text.substring(end)
        return TextFieldValue(updated, TextRange(start + leadSpace.length + 1))
    }

    private fun stripUnescapedMathDelimiters(segment: String): String {
        val out = StringBuilder(segment.length)
        var i = 0
        while (i < segment.length) {
            val ch = segment[i]
            if (ch == '\\' && i + 1 < segment.length) {
                val next = segment[i + 1]
                if (next == '(' || next == ')' || next == '[' || next == ']') {
                    i += 2
                    continue
                }
                out.append(ch).append(next)
                i += 2
                continue
            }
            if (ch == '$') {
                i += 1
                continue
            }
            out.append(ch)
            i += 1
        }
        return out.toString()
    }

    fun moveCaret(
        value: TextFieldValue,
        delta: Int,
    ): TextFieldValue {
        val text = value.text
        if (!value.selection.collapsed) {
            val collapsed =
                if (delta < 0) {
                    value.selection.min.coerceIn(0, text.length)
                } else {
                    value.selection.max.coerceIn(0, text.length)
                }
            return value.copy(selection = TextRange(collapsed))
        }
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

    private fun isEnvControlBrace(
        text: String,
        braceIdx: Int,
    ): Boolean {
        val openIdx =
            if (text[braceIdx] == '{') {
                braceIdx
            } else {
                var depth = 0
                var i = braceIdx - 1
                var found = -1
                while (i >= 0) {
                    if (text[i] == '}' && MathSpanScanner.isUnescapedAt(text, i)) {
                        depth++
                    } else if (text[i] == '{' && MathSpanScanner.isUnescapedAt(text, i)) {
                        if (depth == 0) {
                            found = i
                            break
                        }
                        depth--
                    }
                    i--
                }
                if (found < 0) return false
                found
            }
        val beforeOpen = text.substring(0, openIdx)
        return (beforeOpen.endsWith("\\begin") && endsWithLatexCommand(beforeOpen)) ||
            (beforeOpen.endsWith("\\end") && endsWithLatexCommand(beforeOpen))
    }

    fun jumpNextSlot(value: TextFieldValue): TextFieldValue {
        val text = value.text
        val cur = value.selection.min.coerceIn(0, text.length)
        val span = MathSpanScanner.findActiveSpan(text, cur, editingMode = true) ?: return value
        val limit = span.innerEnd
        val candidates = mutableListOf<Pair<Int, Int>>()

        var closeSearch = cur
        while (closeSearch < limit) {
            val closeIdx = text.indexOf('}', closeSearch)
            if (closeIdx < 0 || closeIdx >= limit) break
            if (MathSpanScanner.isUnescapedAt(text, closeIdx) && !isEnvControlBrace(text, closeIdx)) {
                var pos = closeIdx + 1
                if (pos < limit && text[pos] == '{') {
                    pos++
                } else if (pos + 1 < limit && (text[pos] == '^' || text[pos] == '_') && text[pos + 1] == '{') {
                    pos += 2
                } else if (pos == span.innerEnd && span.outerEnd > span.innerEnd) {
                    pos = span.outerEnd
                }
                candidates += closeIdx to pos
                break
            }
            closeSearch = closeIdx + 1
        }

        val rightIdx = text.indexOf("\\right|", cur)
        if (rightIdx in cur until limit) {
            var pos = rightIdx + "\\right|".length
            if (pos == span.innerEnd && span.outerEnd > span.innerEnd) {
                pos = span.outerEnd
            }
            candidates += rightIdx to pos
        }

        var ampSearch = cur
        while (ampSearch < limit) {
            val ampIdx = text.indexOf('&', ampSearch)
            if (ampIdx < 0 || ampIdx >= limit) break
            if (MathSpanScanner.isUnescapedAt(text, ampIdx)) {
                var pos = ampIdx + 1
                if (pos < limit && text[pos] == '=') pos++
                if (pos < limit && text[pos] == ' ') pos++
                candidates += ampIdx to pos
                break
            }
            ampSearch = ampIdx + 1
        }

        val rowBreakIdx = text.indexOf("\\\\", cur)
        if (rowBreakIdx in cur until limit) {
            var pos = rowBreakIdx + 2
            if (pos < limit && text[pos] == ' ') pos++
            candidates += rowBreakIdx to pos
        }

        var openSearch = cur
        while (openSearch < limit) {
            val openIdx = text.indexOf('{', openSearch)
            if (openIdx < 0 || openIdx >= limit) break
            if (MathSpanScanner.isUnescapedAt(text, openIdx) && !isEnvControlBrace(text, openIdx)) {
                candidates += openIdx to (openIdx + 1)
                break
            }
            openSearch = openIdx + 1
        }

        if (span.outerEnd > span.innerEnd) {
            candidates += span.innerEnd to span.outerEnd
        }

        val best = candidates.minByOrNull { it.first }?.second ?: span.outerEnd
        val target = if (best <= cur && cur < span.outerEnd) span.outerEnd else best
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
        // If caret landed inside a surrogate pair, remove the whole code point cleanly.
        if (start < text.length &&
            Character.isHighSurrogate(text[start - 1]) &&
            Character.isLowSurrogate(text[start])
        ) {
            return TextFieldValue(text.take(start - 1) + text.substring(start + 1), TextRange(start - 1))
        }
        val insideMath = isInsideMath(text, start)
        // Empty `$|$`, `\(|\)`, or `\[|\]` pair inside math deletes both delimiters atomically.
        if (insideMath && start < text.length && text[start - 1] == '$' && text[start] == '$') {
            return TextFieldValue(text.take(start - 1) + text.substring(start + 1), TextRange(start - 1))
        }
        if (insideMath &&
            start >= 2 &&
            start + 2 <= text.length &&
            text[start - 2] == '\\' &&
            text[start] == '\\' &&
            (
                (text[start - 1] == '(' && text[start + 1] == ')') ||
                    (text[start - 1] == '[' && text[start + 1] == ']')
            )
        ) {
            return TextFieldValue(text.take(start - 2) + text.substring(start + 2), TextRange(start - 2))
        }
        // Inside math, remove 2-char escaped non-letter symbols (`\{`, `\}`, `\%`, `\$`, `\\`) and
        // trailing LaTeX commands (`\alpha`) atomically so partial backspaces cannot break escapes.
        if (insideMath) {
            if (start >= 2 &&
                text[start - 2] == '\\' &&
                MathSpanScanner.isUnescapedAt(text, start - 2) &&
                !text[start - 1].isLetter()
            ) {
                return TextFieldValue(text.take(start - 2) + text.substring(start), TextRange(start - 2))
            }
            val cmdStart = latexCommandStart(text.substring(0, start))
            if (cmdStart != null) {
                return TextFieldValue(text.take(cmdStart) + text.substring(start), TextRange(cmdStart))
            }
        }
        val prevCp = Character.codePointBefore(text, start)
        val deleteFrom = (start - Character.charCount(prevCp)).coerceAtLeast(0)
        return TextFieldValue(text.take(deleteFrom) + text.substring(start), TextRange(deleteFrom))
    }

    fun insertSpaceOrPeriod(
        value: TextFieldValue,
        withinDoubleTapWindow: Boolean,
    ): Pair<TextFieldValue, Boolean> {
        val text = value.text
        val start = value.selection.min.coerceIn(0, text.length)
        val end = value.selection.max.coerceIn(start, text.length)
        if (withinDoubleTapWindow &&
            start == end &&
            !isInsideMath(text, start) &&
            start >= 2 &&
            text[start - 1] == ' '
        ) {
            val prev = text[start - 2]
            val prevIsSentenceChar =
                prev.isLetterOrDigit() || prev in charArrayOf(')', ']', '}', '"', '\'')
            val prevClosedMath =
                prev == '$' &&
                    MathSpanScanner.scanSpans(text, editingCaret = start).any { it.outerEnd == start - 1 }
            if (prevIsSentenceChar || prevClosedMath) {
                val updated = text.take(start - 1) + ". " + text.substring(start)
                return TextFieldValue(updated, TextRange(start + 1)) to true
            }
        }
        val updated = text.take(start) + " " + text.substring(end)
        return TextFieldValue(updated, TextRange(start + 1)) to false
    }

    fun deleteWordBackward(value: TextFieldValue): TextFieldValue {
        val text = value.text
        val start = value.selection.min.coerceIn(0, text.length)
        val end = value.selection.max.coerceIn(start, text.length)
        if (start != end) {
            return TextFieldValue(text.take(start) + text.substring(end), TextRange(start))
        }
        if (start == 0 || isInsideMath(text, start)) {
            return backspace(value)
        }
        val stopBoundary =
            MathSpanScanner
                .scanSpans(text, editingCaret = start)
                .filter { it.outerEnd <= start }
                .maxOfOrNull { it.outerEnd }
                ?: 0
        if (start <= stopBoundary) {
            return backspace(value)
        }
        var pos = start
        while (pos > stopBoundary && text[pos - 1] == ' ') {
            pos--
        }
        if (pos == stopBoundary) {
            return TextFieldValue(text.take(pos) + text.substring(start), TextRange(pos))
        }
        val deleteFrom =
            if (text[pos - 1].isLetterOrDigit() || text[pos - 1] == '\'' || text[pos - 1] == '_') {
                while (pos > stopBoundary &&
                    (text[pos - 1].isLetterOrDigit() || text[pos - 1] == '\'' || text[pos - 1] == '_')
                ) {
                    pos--
                }
                pos
            } else {
                val prevCp = Character.codePointBefore(text, pos)
                (pos - Character.charCount(prevCp)).coerceAtLeast(stopBoundary)
            }
        return TextFieldValue(text.take(deleteFrom) + text.substring(start), TextRange(deleteFrom))
    }

    fun windowedPreviewParts(
        text: String,
        caret: Int,
        maxChars: Int = 28,
    ): PreviewWindow {
        val limit = maxChars.coerceAtLeast(3)
        var safeCaret = caret.coerceIn(0, text.length)
        if (safeCaret > 0 && safeCaret < text.length &&
            Character.isHighSurrogate(text[safeCaret - 1]) &&
            Character.isLowSurrogate(text[safeCaret])
        ) {
            safeCaret -= 1
        }
        val beforeTokens = splitCodePoints(text.substring(0, safeCaret))
        val afterTokens = splitCodePoints(text.substring(safeCaret))
        val totalWithoutCaret = (limit - 1).coerceAtLeast(2)

        if (beforeTokens.size + afterTokens.size <= totalWithoutCaret) {
            return PreviewWindow(
                prefixEllipsis = false,
                beforeCaret = beforeTokens.joinToString(""),
                afterCaret = afterTokens.joinToString(""),
                suffixEllipsis = false,
            )
        }

        val leftHalf = totalWithoutCaret / 2
        val rightHalf = totalWithoutCaret - leftHalf
        val needLeftEllipsis: Boolean
        val needRightEllipsis: Boolean
        val leftCount: Int
        val rightCount: Int

        when {
            beforeTokens.size > leftHalf && afterTokens.size <= rightHalf -> {
                needLeftEllipsis = true
                needRightEllipsis = false
                rightCount = afterTokens.size
                leftCount = (totalWithoutCaret - 1 - rightCount).coerceAtLeast(0)
            }

            afterTokens.size > rightHalf && beforeTokens.size <= leftHalf -> {
                needLeftEllipsis = false
                needRightEllipsis = true
                leftCount = beforeTokens.size
                rightCount = (totalWithoutCaret - 1 - leftCount).coerceAtLeast(0)
            }

            else -> {
                needLeftEllipsis = true
                needRightEllipsis = true
                val contentBudget = (totalWithoutCaret - 2).coerceAtLeast(0)
                leftCount = contentBudget / 2
                rightCount = contentBudget - leftCount
            }
        }

        val leftSlice = beforeTokens.takeLast(leftCount).joinToString("")
        val rightSlice = afterTokens.take(rightCount).joinToString("")
        return PreviewWindow(
            prefixEllipsis = needLeftEllipsis,
            beforeCaret = leftSlice,
            afterCaret = rightSlice,
            suffixEllipsis = needRightEllipsis,
        )
    }

    fun windowedPreview(
        text: String,
        caret: Int,
        maxChars: Int = 28,
    ): String = windowedPreviewParts(text, caret, maxChars).render("|")

    private fun splitCodePoints(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val tokens = ArrayList<String>(text.length)
        var i = 0
        while (i < text.length) {
            val cp = Character.codePointAt(text, i)
            val count = Character.charCount(cp)
            tokens += text.substring(i, (i + count).coerceAtMost(text.length))
            i += count
        }
        return tokens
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

    fun peek(): TextFieldValue? = history.lastOrNull()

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
