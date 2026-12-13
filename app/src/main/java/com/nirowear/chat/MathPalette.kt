package com.nirowear.chat

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.nirowear.R
import com.nirowear.renderer.MAX_INLINE_MATH_SCAN
import com.nirowear.renderer.MathDelimKind
import com.nirowear.renderer.MathSpan
import com.nirowear.renderer.MathSpanScanner
import com.nirowear.renderer.NativeMathGuard
import java.text.BreakIterator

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
                        secondary = MathKey("i", "i", R.string.chat_math_key_var_i, isRaw = true, id = "sec_var_i"),
                    ),
                    MathKey(
                        "y",
                        "y",
                        R.string.chat_math_key_var_y,
                        isRaw = true,
                        id = "var_y",
                        secondary = MathKey("j", "j", R.string.chat_math_key_var_j, isRaw = true, id = "sec_var_j"),
                    ),
                    MathKey(
                        "n",
                        "n",
                        R.string.chat_math_key_var_n,
                        isRaw = true,
                        id = "var_n",
                        secondary = MathKey("k", "k", R.string.chat_math_key_var_k, isRaw = true, id = "sec_var_k"),
                    ),
                    MathKey(
                        "a",
                        "a",
                        R.string.chat_math_key_var_a,
                        isRaw = true,
                        id = "var_a",
                        secondary = MathKey("q", "q", R.string.chat_math_key_var_q, isRaw = true, id = "sec_var_q"),
                    ),
                    MathKey(
                        "b",
                        "b",
                        R.string.chat_math_key_var_b,
                        isRaw = true,
                        id = "var_b",
                        secondary = MathKey("z", "z", R.string.chat_math_key_var_z, isRaw = true, id = "sec_var_z"),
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
                    MathKey("$", "\\$", R.string.chat_math_key_dollar, unicodeInsert = "$", id = "dollar"),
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
                    MathKey(
                        "θ",
                        "\\theta",
                        R.string.chat_math_key_theta,
                        id = "theta",
                        secondary =
                            MathKey(
                                "ϑ",
                                "\\vartheta",
                                R.string.chat_math_key_vartheta,
                                unicodeInsert = "ϑ",
                                id = "sec_vartheta",
                            ),
                    ),
                    MathKey("ι", "\\iota", R.string.chat_math_key_iota, id = "iota"),
                    MathKey("κ", "\\kappa", R.string.chat_math_key_kappa, id = "kappa"),
                    MathKey("λ", "\\lambda", R.string.chat_math_key_lambda, id = "lambda"),
                    MathKey("μ", "\\mu", R.string.chat_math_key_mu, id = "mu"),
                    MathKey("ν", "\\nu", R.string.chat_math_key_nu, id = "nu"),
                    MathKey("ξ", "\\xi", R.string.chat_math_key_xi, id = "xi"),
                    MathKey("π", "\\pi", R.string.chat_math_key_pi, id = "pi"),
                    MathKey(
                        "ρ",
                        "\\rho",
                        R.string.chat_math_key_rho,
                        id = "rho",
                        secondary =
                            MathKey(
                                "ϱ",
                                "\\varrho",
                                R.string.chat_math_key_varrho,
                                unicodeInsert = "ϱ",
                                id = "sec_varrho",
                            ),
                    ),
                    MathKey("σ", "\\sigma", R.string.chat_math_key_sigma, id = "sigma"),
                    MathKey("τ", "\\tau", R.string.chat_math_key_tau, id = "tau"),
                    MathKey("υ", "\\upsilon", R.string.chat_math_key_upsilon, unicodeInsert = "υ", id = "upsilon"),
                    MathKey("φ", "\\varphi", R.string.chat_math_key_varphi, unicodeInsert = "φ", id = "varphi"),
                    MathKey("ϕ", "\\phi", R.string.chat_math_key_phi, unicodeInsert = "ϕ", id = "phi"),
                    MathKey("χ", "\\chi", R.string.chat_math_key_chi, id = "chi"),
                    MathKey("ψ", "\\psi", R.string.chat_math_key_psi, id = "psi"),
                    MathKey("ω", "\\omega", R.string.chat_math_key_omega, id = "omega"),
                    MathKey("Γ", "\\Gamma", R.string.chat_math_key_cap_gamma, id = "cap_gamma"),
                    MathKey("Δ", "\\Delta", R.string.chat_math_key_cap_delta, id = "cap_delta"),
                    MathKey("Θ", "\\Theta", R.string.chat_math_key_cap_theta, id = "cap_theta"),
                    MathKey("Λ", "\\Lambda", R.string.chat_math_key_cap_lambda, id = "cap_lambda"),
                    MathKey("Ξ", "\\Xi", R.string.chat_math_key_cap_xi, unicodeInsert = "Ξ", id = "cap_xi"),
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
                    MathKey("°", "^\\circ", R.string.chat_math_key_degree, unicodeInsert = "°", id = "degree"),
                    MathKey("ℏ", "\\hbar", R.string.chat_math_key_hbar, unicodeInsert = "ℏ", id = "hbar"),
                    MathKey("⊕", "\\oplus", R.string.chat_math_key_oplus, unicodeInsert = "⊕", id = "oplus"),
                    MathKey("⊗", "\\otimes", R.string.chat_math_key_otimes, unicodeInsert = "⊗", id = "otimes"),
                    MathKey("⊖", "\\ominus", R.string.chat_math_key_ominus, unicodeInsert = "⊖", id = "ominus"),
                    MathKey("†", "\\dagger", R.string.chat_math_key_dagger, unicodeInsert = "†", id = "dagger"),
                    MathKey("⊥", "\\perp", R.string.chat_math_key_perp, unicodeInsert = "⊥", id = "perp"),
                    MathKey("⊤", "\\top", R.string.chat_math_key_top, unicodeInsert = "⊤", id = "top"),
                    MathKey("∥", "\\parallel", R.string.chat_math_key_parallel, unicodeInsert = "∥", id = "parallel"),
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
                    MathKey("≃", "\\simeq", R.string.chat_math_key_simeq, unicodeInsert = "≃", id = "simeq"),
                    MathKey("≅", "\\cong", R.string.chat_math_key_cong, unicodeInsert = "≅", id = "cong"),
                    MathKey("⪯", "\\preceq", R.string.chat_math_key_preceq, unicodeInsert = "⪯", id = "preceq"),
                    MathKey("⪰", "\\succeq", R.string.chat_math_key_succeq, unicodeInsert = "⪰", id = "succeq"),
                    MathKey(
                        "≢",
                        "\\not\\equiv",
                        R.string.chat_math_key_not_equiv,
                        unicodeInsert = "≢",
                        id = "not_equiv",
                    ),
                    MathKey("∣", "\\mid", R.string.chat_math_key_mid, unicodeInsert = "∣", id = "mid"),
                ),
            MathCategory.LOGIC_SETS to
                listOf(
                    MathKey("∈", "\\in", R.string.chat_math_key_in, id = "in"),
                    MathKey("∉", "\\notin", R.string.chat_math_key_notin, id = "notin"),
                    MathKey("∋", "\\ni", R.string.chat_math_key_ni, unicodeInsert = "∋", id = "ni"),
                    MathKey("⊂", "\\subset", R.string.chat_math_key_subset, id = "subset"),
                    MathKey("⊆", "\\subseteq", R.string.chat_math_key_subseteq, id = "subseteq"),
                    MathKey("⊃", "\\supset", R.string.chat_math_key_supset, unicodeInsert = "⊃", id = "supset"),
                    MathKey("⊇", "\\supseteq", R.string.chat_math_key_supseteq, unicodeInsert = "⊇", id = "supseteq"),
                    MathKey("∪", "\\cup", R.string.chat_math_key_cup, id = "cup"),
                    MathKey("∩", "\\cap", R.string.chat_math_key_cap, id = "cap"),
                    MathKey("⋃", "\\bigcup", R.string.chat_math_key_bigcup, unicodeInsert = "⋃", id = "bigcup"),
                    MathKey("⋂", "\\bigcap", R.string.chat_math_key_bigcap, unicodeInsert = "⋂", id = "bigcap"),
                    MathKey("∅", "\\emptyset", R.string.chat_math_key_emptyset, id = "emptyset"),
                    MathKey("∀", "\\forall", R.string.chat_math_key_forall, id = "forall"),
                    MathKey("∃", "\\exists", R.string.chat_math_key_exists, id = "exists"),
                    MathKey(
                        "∃!",
                        "\\exists!",
                        R.string.chat_math_key_exists_unique,
                        unicodeInsert = "∃!",
                        id = "exists_unique",
                    ),
                    MathKey("¬", "\\neg", R.string.chat_math_key_neg, id = "neg"),
                    MathKey("∧", "\\land", R.string.chat_math_key_land, id = "land"),
                    MathKey("∨", "\\lor", R.string.chat_math_key_lor, id = "lor"),
                    MathKey("⋀", "\\bigwedge", R.string.chat_math_key_bigwedge, unicodeInsert = "⋀", id = "bigwedge"),
                    MathKey("⋁", "\\bigvee", R.string.chat_math_key_bigvee, unicodeInsert = "⋁", id = "bigvee"),
                    MathKey("∴", "\\therefore", R.string.chat_math_key_therefore, id = "therefore"),
                    MathKey("∵", "\\because", R.string.chat_math_key_because, unicodeInsert = "∵", id = "because"),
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
                    MathKey(
                        "⟹",
                        "\\Longrightarrow",
                        R.string.chat_math_key_long_implies,
                        unicodeInsert = "⟹",
                        id = "long_implies",
                    ),
                    MathKey(
                        "⟺",
                        "\\Longleftrightarrow",
                        R.string.chat_math_key_long_iff,
                        unicodeInsert = "⟺",
                        id = "long_iff",
                    ),
                    MathKey(
                        "↪",
                        "\\hookrightarrow",
                        R.string.chat_math_key_hookrightarrow,
                        unicodeInsert = "↪",
                        id = "hookrightarrow",
                    ),
                    MathKey(
                        "→{}",
                        "\\xrightarrow{}",
                        R.string.chat_math_key_xrightarrow,
                        unicodeInsert = "→",
                        forceMathWrap = true,
                        id = "xrightarrow",
                    ),
                    MathKey(
                        "←{}",
                        "\\xleftarrow{}",
                        R.string.chat_math_key_xleftarrow,
                        unicodeInsert = "←",
                        forceMathWrap = true,
                        id = "xleftarrow",
                    ),
                    MathKey(
                        "⇑",
                        "\\Uparrow",
                        R.string.chat_math_key_cap_uparrow,
                        unicodeInsert = "⇑",
                        id = "cap_uparrow",
                    ),
                    MathKey(
                        "⇓",
                        "\\Downarrow",
                        R.string.chat_math_key_cap_downarrow,
                        unicodeInsert = "⇓",
                        id = "cap_downarrow",
                    ),
                ),
            MathCategory.STRUCTURES to
                listOf(
                    MathKey("a/b", "\\frac{}{}", R.string.chat_math_key_frac, forceMathWrap = true, id = "frac"),
                    MathKey("√x", "\\sqrt{}", R.string.chat_math_key_sqrt, forceMathWrap = true, id = "sqrt"),
                    MathKey("ⁿ√x", "\\sqrt[]{}", R.string.chat_math_key_nroot, forceMathWrap = true, id = "nroot"),
                    MathKey("xⁿ", "^{}", R.string.chat_math_key_sup, forceMathWrap = true, id = "sup"),
                    MathKey("xₙ", "_{}", R.string.chat_math_key_sub, forceMathWrap = true, id = "sub"),
                    MathKey("|x|", "\\left|\\right|", R.string.chat_math_key_abs, forceMathWrap = true, id = "abs"),
                    MathKey(
                        "‖x‖",
                        "\\left\\|\\right\\|",
                        R.string.chat_math_key_norm,
                        forceMathWrap = true,
                        id = "norm",
                    ),
                    MathKey(
                        "⟨x⟩",
                        "\\langle \\rangle",
                        R.string.chat_math_key_langle_rangle,
                        forceMathWrap = true,
                        id = "langle_rangle",
                    ),
                    MathKey(
                        "⌊x⌋",
                        "\\lfloor \\rfloor",
                        R.string.chat_math_key_floor,
                        forceMathWrap = true,
                        id = "floor",
                    ),
                    MathKey("⌈x⌉", "\\lceil \\rceil", R.string.chat_math_key_ceil, forceMathWrap = true, id = "ceil"),
                    MathKey("txt", "\\text{}", R.string.chat_math_key_text, forceMathWrap = true, id = "text_box"),
                    MathKey("∑", "\\sum_{}^{}", R.string.chat_math_key_sum, forceMathWrap = true, id = "sum"),
                    MathKey("∏", "\\prod_{}^{}", R.string.chat_math_key_prod, forceMathWrap = true, id = "prod"),
                    MathKey("∫", "\\int_{}^{}", R.string.chat_math_key_int, forceMathWrap = true, id = "int"),
                    MathKey(
                        "∬",
                        "\\iint",
                        R.string.chat_math_key_iint,
                        unicodeInsert = "∬",
                        forceMathWrap = true,
                        id = "iint",
                    ),
                    MathKey("∮", "\\oint_{}", R.string.chat_math_key_oint, forceMathWrap = true, id = "oint"),
                    MathKey("lim", "\\lim_{}", R.string.chat_math_key_lim, forceMathWrap = true, id = "lim"),
                    MathKey("nCr", "\\binom{}{}", R.string.chat_math_key_binom, forceMathWrap = true, id = "binom"),
                    MathKey("vec", "\\vec{}", R.string.chat_math_key_vec, forceMathWrap = true, id = "vec"),
                    MathKey("x̄", "\\bar{}", R.string.chat_math_key_bar, forceMathWrap = true, id = "bar"),
                    MathKey("x̂", "\\hat{}", R.string.chat_math_key_hat, forceMathWrap = true, id = "hat"),
                    MathKey("ẋ", "\\dot{}", R.string.chat_math_key_dot_acc, forceMathWrap = true, id = "dot_acc"),
                    MathKey(
                        "x̃",
                        "\\tilde{}",
                        R.string.chat_math_key_tilde_acc,
                        forceMathWrap = true,
                        id = "tilde_acc",
                    ),
                    MathKey(
                        "AB̄",
                        "\\overline{}",
                        R.string.chat_math_key_overline,
                        forceMathWrap = true,
                        id = "overline",
                    ),
                    MathKey(
                        "x̲",
                        "\\underline{}",
                        R.string.chat_math_key_underline,
                        forceMathWrap = true,
                        id = "underline",
                    ),
                    MathKey("bf", "\\mathbf{}", R.string.chat_math_key_mathbf, forceMathWrap = true, id = "mathbf"),
                    MathKey(
                        "[M]",
                        "\\begin{pmatrix} & \\\\ & \\end{pmatrix}",
                        R.string.chat_math_key_matrix,
                        forceMathWrap = true,
                        id = "matrix",
                    ),
                    MathKey(
                        "[B]",
                        "\\begin{bmatrix} & \\\\ & \\end{bmatrix}",
                        R.string.chat_math_key_bmatrix,
                        forceMathWrap = true,
                        id = "bmatrix",
                    ),
                    MathKey(
                        "|M|",
                        "\\begin{vmatrix} & \\\\ & \\end{vmatrix}",
                        R.string.chat_math_key_vmatrix,
                        forceMathWrap = true,
                        id = "vmatrix",
                    ),
                    MathKey(
                        "{..",
                        "\\begin{cases} & \\\\ & \\end{cases}",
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
                    MathKey("⋮", "\\vdots", R.string.chat_math_key_vdots, unicodeInsert = "⋮", id = "vdots"),
                    MathKey("⋱", "\\ddots", R.string.chat_math_key_ddots, unicodeInsert = "⋱", id = "ddots"),
                    MathKey("∠", "\\angle", R.string.chat_math_key_angle, id = "angle"),
                ),
            MathCategory.FUNCTIONS to
                listOf(
                    MathKey(
                        "sin",
                        "\\sin",
                        R.string.chat_math_key_sin,
                        unicodeInsert = "sin(",
                        id = "sin",
                        secondary =
                            MathKey(
                                "asin",
                                "\\arcsin",
                                R.string.chat_math_key_arcsin,
                                unicodeInsert = "arcsin(",
                                id = "sec_arcsin",
                            ),
                    ),
                    MathKey(
                        "cos",
                        "\\cos",
                        R.string.chat_math_key_cos,
                        unicodeInsert = "cos(",
                        id = "cos",
                        secondary =
                            MathKey(
                                "acos",
                                "\\arccos",
                                R.string.chat_math_key_arccos,
                                unicodeInsert = "arccos(",
                                id = "sec_arccos",
                            ),
                    ),
                    MathKey(
                        "tan",
                        "\\tan",
                        R.string.chat_math_key_tan,
                        unicodeInsert = "tan(",
                        id = "tan",
                        secondary =
                            MathKey(
                                "atan",
                                "\\arctan",
                                R.string.chat_math_key_arctan,
                                unicodeInsert = "arctan(",
                                id = "sec_arctan",
                            ),
                    ),
                    MathKey("log", "\\log", R.string.chat_math_key_log, unicodeInsert = "log(", id = "log"),
                    MathKey("log₂", "\\log_{2}", R.string.chat_math_key_log2, unicodeInsert = "log₂(", id = "log2"),
                    MathKey("ln", "\\ln", R.string.chat_math_key_ln, unicodeInsert = "ln(", id = "ln"),
                    MathKey("exp", "\\exp", R.string.chat_math_key_exp, unicodeInsert = "exp(", id = "exp"),
                    MathKey("max", "\\max", R.string.chat_math_key_max, unicodeInsert = "max(", id = "max"),
                    MathKey("min", "\\min", R.string.chat_math_key_min, unicodeInsert = "min(", id = "min"),
                    MathKey("ℝ", "\\mathbb{R}", R.string.chat_math_key_reals, unicodeInsert = "ℝ", id = "reals"),
                    MathKey("ℤ", "\\mathbb{Z}", R.string.chat_math_key_integers, unicodeInsert = "ℤ", id = "integers"),
                    MathKey("ℕ", "\\mathbb{N}", R.string.chat_math_key_naturals, unicodeInsert = "ℕ", id = "naturals"),
                    MathKey("ℂ", "\\mathbb{C}", R.string.chat_math_key_complex, unicodeInsert = "ℂ", id = "complex"),
                    MathKey(
                        "ℚ",
                        "\\mathbb{Q}",
                        R.string.chat_math_key_rationals,
                        unicodeInsert = "ℚ",
                        id = "rationals",
                    ),
                    MathKey(
                        "𝔼",
                        "\\mathbb{E}",
                        R.string.chat_math_key_expectation,
                        unicodeInsert = "𝔼",
                        id = "expectation",
                    ),
                    MathKey(
                        "ℙ",
                        "\\mathbb{P}",
                        R.string.chat_math_key_probability,
                        unicodeInsert = "ℙ",
                        id = "probability",
                    ),
                    MathKey("𝒪", "\\mathcal{O}", R.string.chat_math_key_big_o, unicodeInsert = "O(", id = "big_o"),
                    MathKey("det", "\\det", R.string.chat_math_key_det, unicodeInsert = "det(", id = "det"),
                    MathKey("tr", "\\mathrm{tr}", R.string.chat_math_key_trace, unicodeInsert = "tr(", id = "trace"),
                    MathKey("gcd", "\\gcd", R.string.chat_math_key_gcd, unicodeInsert = "gcd(", id = "gcd"),
                    MathKey("mod", "\\bmod", R.string.chat_math_key_bmod, unicodeInsert = " mod ", id = "bmod"),
                ),
        )

    val allKeys: List<MathKey> by lazy { keysByCategory.values.flatten() }

    val allKeysWithSecondaries: List<MathKey> by lazy {
        buildList {
            for (key in allKeys) {
                add(key)
                key.secondary?.let { add(it) }
            }
        }
    }

    private val keysById: Map<String, MathKey> by lazy {
        buildMap {
            for (key in allKeys) {
                putIfAbsent(key.id, key)
                key.secondary?.let { putIfAbsent(it.id, it) }
            }
        }
    }

    private val alphaMathMruAliases: Map<String, String> =
        mapOf(
            "alpha_math_sup" to "sec_caret_wrap",
            "alpha_math_sub" to "sec_sub_wrap",
            "alpha_math_star" to "star",
            "alpha_math_slash" to "slash",
            "alpha_math_pipe" to "pipe",
            "alpha_math_eq" to "equals",
            "alpha_math_to" to "to",
            "alpha_math_lbrace" to "lbrace",
            "alpha_math_rbrace" to "rbrace",
            "alpha_math_in" to "in",
            "alpha_math_varepsilon" to "varepsilon",
        )

    fun canonicalMruId(id: String): String? {
        val trimmed = id.trim()
        val mapped = alphaMathMruAliases[trimmed] ?: trimmed
        return if (keysById.containsKey(mapped)) mapped else null
    }

    fun findKeyById(id: String): MathKey? = keysById[id]
}

internal data class EditResult(
    val text: String,
    val selection: TextRange,
    val undoKind: UndoEditKind = UndoEditKind.MACRO,
) {
    fun toTextFieldValue(): TextFieldValue = TextFieldValue(text, selection)
}

internal enum class UndoEditKind {
    TYPING,
    WHITESPACE,
    NEWLINE,
    DELETE,
    MACRO,
    SHORTHAND,
    EXTERNAL,
}

internal data class LatexMacroEntry(
    val command: String,
    val insert: String,
    val cursorOffset: Int,
    val label: String,
    val hint: String = command,
    val forceMathWrap: Boolean = false,
    val id: String = command,
    val aliases: List<String> = emptyList(),
)

internal data class ActiveMacroMatch(
    val prefixStart: Int,
    val prefixEnd: Int,
    val query: String,
    val insideMath: Boolean,
    val matches: List<LatexMacroEntry>,
)

internal sealed interface ShorthandOutcome {
    val result: TextFieldValue

    data class Plain(
        override val result: TextFieldValue,
    ) : ShorthandOutcome

    data class Expanded(
        override val result: TextFieldValue,
        val preExpansionLiteral: TextFieldValue,
        val trigger: String,
        val replacement: String,
    ) : ShorthandOutcome
}

internal data class ActiveMathEnv(
    val envName: String,
    val beginStart: Int,
    val bodyStart: Int,
    val bodyEnd: Int,
    val endEnd: Int,
)

internal object LatexMacroIndex {
    private val commandHeadRegex = Regex("""^\\[a-zA-Z]+""")

    private fun entry(
        command: String,
        insert: String = command,
        label: String = command.removePrefix("\\"),
        hint: String = command,
        forceMathWrap: Boolean = insert.contains("{}") || insert.contains("\\begin{") || insert.contains("\\left"),
        id: String = command,
        aliases: List<String> = emptyList(),
    ): LatexMacroEntry =
        LatexMacroEntry(
            command = command,
            insert = insert,
            cursorOffset = MathPaletteEditor.computeTemplateCaretOffset(insert),
            label = label,
            hint = hint,
            forceMathWrap = forceMathWrap,
            id = id,
            aliases = aliases,
        )

    private val catalogAliasesByInsert: Map<String, List<String>> =
        mapOf(
            "\\left|\\right|" to listOf("\\abs"),
            "\\left\\|\\right\\|" to listOf("\\norm"),
            "\\sqrt[]{}" to listOf("\\nroot"),
            "\\log_{2}" to listOf("\\log2", "\\log_2"),
            "\\mathbb{R}" to listOf("\\reals"),
            "\\mathbb{C}" to listOf("\\compl"),
            "\\to" to listOf("\\rarr", "\\rightarrow"),
            "\\leftarrow" to listOf("\\larr"),
            "\\leftrightarrow" to listOf("\\lrarr"),
            "\\Rightarrow" to listOf("\\implies"),
            "\\Leftrightarrow" to listOf("\\iff"),
            "\\Leftarrow" to listOf("\\impliedby"),
            "\\binom{}{}" to listOf("\\binom", "\\ncr"),
        )

    val entries: List<LatexMacroEntry> by lazy {
        val list = mutableListOf<LatexMacroEntry>()
        val seen = mutableSetOf<Pair<String, String>>()
        val seenIds = mutableSetOf<String>()

        fun add(item: LatexMacroEntry) {
            if (item.insert.contains('\n')) return
            if (!NativeMathGuard.isSafe(item.insert)) return
            if (seen.add(item.command to item.insert)) {
                val uniqueId =
                    if (seenIds.add(item.id)) {
                        item.id
                    } else {
                        var suffix = 2
                        while (!seenIds.add("${item.id}_$suffix")) suffix++
                        "${item.id}_$suffix"
                    }
                list += if (uniqueId == item.id) item else item.copy(id = uniqueId)
            }
        }

        for (key in MathPalette.allKeysWithSecondaries) {
            if (key.isRaw) continue
            val insert = key.insert
            if (!insert.startsWith("\\")) continue
            val (cmd, displayLabel) =
                when {
                    insert == "\\left|\\right|" -> {
                        "\\left|" to "|"
                    }

                    insert == "\\left\\|\\right\\|" -> {
                        "\\left\\|" to "‖"
                    }

                    insert == "\\log" -> {
                        "\\log" to "log"
                    }

                    insert == "\\log_{2}" -> {
                        "\\log₂" to "log₂"
                    }

                    insert == "\\sqrt{}" -> {
                        "\\sqrt" to "sqrt"
                    }

                    insert == "\\sqrt[]{}" -> {
                        "\\sqrt[]" to "sqrt[]"
                    }

                    insert == "\\begin{aligned} &= \\\\ &= \\end{aligned}" -> {
                        "\\begin{aligned}" to "&="
                    }

                    insert.startsWith("\\begin{") -> {
                        val close = insert.indexOf('}')
                        val head = if (close > 0) insert.substring(0, close + 1) else insert
                        head to key.label
                    }

                    insert.startsWith(
                        "\\mathbb{",
                    ) || insert.startsWith("\\mathcal{") || insert.startsWith("\\mathrm{") -> {
                        val close = insert.indexOf('}')
                        val head = if (close > 0) insert.substring(0, close + 1) else insert
                        head to key.label
                    }

                    insert == "\\not\\equiv" -> {
                        "\\not\\equiv" to key.label
                    }

                    else -> {
                        val head = commandHeadRegex.find(insert)?.value ?: continue
                        head to key.label
                    }
                }
            add(
                entry(
                    command = cmd,
                    insert = insert,
                    label = displayLabel,
                    hint = insert,
                    forceMathWrap = key.forceMathWrap,
                    id = cmd,
                    aliases = catalogAliasesByInsert[insert].orEmpty(),
                ),
            )
        }

        val extras =
            listOf(
                entry("\\le", label = "≤"),
                entry("\\ge", label = "≥"),
                entry("\\ne", label = "≠"),
                entry("\\rightarrow", label = "→", aliases = listOf("\\rarr", "\\to")),
                entry("\\implies", "\\Longrightarrow", label = "⟹"),
                entry("\\iff", "\\Longleftrightarrow", label = "⟺"),
                entry("\\impliedby", "\\Longleftarrow", label = "⟸"),
                entry("\\sinh", label = "sinh"),
                entry("\\cosh", label = "cosh"),
                entry("\\tanh", label = "tanh"),
                entry("\\sec", label = "sec"),
                entry("\\csc", label = "csc"),
                entry("\\cot", label = "cot"),
                entry("\\inf", label = "inf"),
                entry("\\sup", label = "sup"),
                entry("\\limsup", label = "limsup"),
                entry("\\liminf", label = "liminf"),
                entry("\\ker", label = "ker"),
                entry("\\dim", label = "dim"),
                entry("\\deg", label = "deg"),
                entry("\\arg", label = "arg"),
                entry("\\operatorname", "\\operatorname{}", label = "op", forceMathWrap = true),
                entry("\\mathbb", "\\mathbb{}", label = "bb", forceMathWrap = true),
                entry("\\mathfrak", "\\mathfrak{}", label = "frak", forceMathWrap = true),
                entry("\\mathcal", "\\mathcal{}", label = "cal", forceMathWrap = true),
                entry("\\mathrm", "\\mathrm{}", label = "rm", forceMathWrap = true),
                entry("\\mathit", "\\mathit{}", label = "it", forceMathWrap = true),
                entry("\\mathsf", "\\mathsf{}", label = "sf", forceMathWrap = true),
                entry("\\texttt", "\\texttt{}", label = "tt", forceMathWrap = true),
                entry("\\boldsymbol", "\\boldsymbol{}", label = "bsym", forceMathWrap = true),
                entry("\\ddot", "\\ddot{}", label = "ẍ", forceMathWrap = true),
                entry("\\widehat", "\\widehat{}", label = "x̂", forceMathWrap = true),
                entry("\\widetilde", "\\widetilde{}", label = "x̃", forceMathWrap = true),
                entry("\\overrightarrow", "\\overrightarrow{}", label = "x⃗", forceMathWrap = true),
                entry("\\underbrace", "\\underbrace{}_{}", label = "ubrace", forceMathWrap = true),
                entry("\\overbrace", "\\overbrace{}^{}", label = "obrace", forceMathWrap = true),
                entry("\\boxed", "\\boxed{}", label = "box", forceMathWrap = true),
                entry("\\cancel", "\\cancel{}", label = "cancel", forceMathWrap = true),
                entry("\\dfrac", "\\dfrac{}{}", label = "dfrac", forceMathWrap = true),
                entry("\\tfrac", "\\tfrac{}{}", label = "tfrac", forceMathWrap = true),
                entry("\\iiint", label = "∭"),
                entry("\\bigoplus", label = "⨁"),
                entry("\\bigotimes", label = "⨂"),
                entry("\\ell", label = "ℓ"),
                entry("\\Re", label = "ℜ"),
                entry("\\Im", label = "ℑ"),
                entry("\\quad", label = "␣"),
                entry("\\qquad", label = "␣␣"),
                entry("\\left(", "\\left(\\right)", label = ")", forceMathWrap = true),
                entry("\\left[", "\\left[\\right]", label = "]", forceMathWrap = true),
                entry("\\left\\{", "\\left\\{\\right\\}", label = "}", forceMathWrap = true),
                entry("\\pmod", "\\pmod{}", label = "pmod", forceMathWrap = true),
                entry("\\begin{matrix}", "\\begin{matrix} & \\\\ & \\end{matrix}", label = "mat", forceMathWrap = true),
                entry(
                    "\\begin{align}",
                    "\\begin{align} &= \\\\ &= \\end{align}",
                    label = "align",
                    forceMathWrap = true,
                ),
                entry(
                    "\\begin{align*}",
                    "\\begin{align*} &= \\\\ &= \\end{align*}",
                    label = "align*",
                    forceMathWrap = true,
                ),
                entry(
                    "\\begin{Bmatrix}",
                    "\\begin{Bmatrix} & \\\\ & \\end{Bmatrix}",
                    label = "{M}",
                    forceMathWrap = true,
                ),
                entry(
                    "\\begin{Vmatrix}",
                    "\\begin{Vmatrix} & \\\\ & \\end{Vmatrix}",
                    label = "‖M‖",
                    forceMathWrap = true,
                ),
                entry(
                    "\\begin{smallmatrix}",
                    "\\begin{smallmatrix} & \\\\ & \\end{smallmatrix}",
                    label = "smat",
                    forceMathWrap = true,
                ),
                entry("\\begin{gather}", "\\begin{gather} \\\\ \\end{gather}", label = "gath", forceMathWrap = true),
                entry(
                    "\\begin{gathered}",
                    "\\begin{gathered} \\\\ \\end{gathered}",
                    label = "gathd",
                    forceMathWrap = true,
                ),
            )
        for (extra in extras) add(extra)
        list
    }

    val knownCommandHeads: Set<String> by lazy {
        entries.mapNotNull { commandHeadRegex.find(it.command)?.value }.toSet()
    }

    fun search(
        query: String,
        limit: Int = 8,
    ): List<LatexMacroEntry> {
        if (!query.startsWith("\\") || query.length < 2) return emptyList()
        val qLower = query.lowercase()
        val qBare = qLower.removePrefix("\\")
        val exact = mutableListOf<LatexMacroEntry>()
        val aliasExact = mutableListOf<LatexMacroEntry>()
        val prefix = mutableListOf<LatexMacroEntry>()
        val aliasPrefix = mutableListOf<LatexMacroEntry>()
        val contains = mutableListOf<LatexMacroEntry>()
        val aliasContains = mutableListOf<LatexMacroEntry>()
        for (item in entries) {
            val cmdLower = item.command.lowercase()
            when {
                cmdLower == qLower -> {
                    exact += item
                }

                cmdLower.startsWith(qLower) -> {
                    prefix += item
                }

                cmdLower.contains(qBare) -> {
                    contains += item
                }

                else -> {
                    val aliasesLower = item.aliases.map { it.lowercase() }
                    when {
                        aliasesLower.any { it == qLower } -> aliasExact += item
                        aliasesLower.any { it.startsWith(qLower) } -> aliasPrefix += item
                        aliasesLower.any { it.contains(qBare) } -> aliasContains += item
                    }
                }
            }
        }
        prefix.sortWith(compareBy({ it.command.length }, { it.command }))
        aliasPrefix.sortWith(compareBy({ it.command.length }, { it.command }))
        contains.sortWith(compareBy({ it.command.length }, { it.command }))
        aliasContains.sortWith(compareBy({ it.command.length }, { it.command }))
        return (exact + aliasExact + prefix + aliasPrefix + contains + aliasContains)
            .distinctBy { it.id }
            .take(limit.coerceAtLeast(1))
    }

    fun activeLatexMacroPrefix(
        text: String,
        selection: TextRange,
    ): ActiveMacroMatch? {
        if (!selection.collapsed) return null
        val pos = selection.min.coerceIn(0, text.length)
        if (pos < 2) return null
        var idx = pos - 1
        while (idx >= 0 && (text[idx].isLetter() || text[idx] == '{' || text[idx] == '*')) {
            idx--
        }
        if (idx < 0 || text[idx] != '\\') return null
        if (!MathSpanScanner.isUnescapedAt(text, idx)) return null
        val query = text.substring(idx, pos)
        if (query.length < 2 || !query[1].isLetter()) return null
        val insideMath = MathPaletteEditor.isInsideMath(text, pos)
        val matches = search(query)
        if (matches.isEmpty()) return null
        return ActiveMacroMatch(
            prefixStart = idx,
            prefixEnd = pos,
            query = query,
            insideMath = insideMath,
            matches = matches,
        )
    }

    fun applyLatexMacroCompletion(
        text: String,
        selection: TextRange,
        entry: LatexMacroEntry,
    ): EditResult {
        val active = activeLatexMacroPrefix(text, selection)
        val replaceStart = active?.prefixStart ?: selection.min.coerceIn(0, text.length)
        val replaceEnd = active?.prefixEnd ?: selection.max.coerceIn(replaceStart, text.length)
        val insideMath = MathPaletteEditor.isInsideMath(text, replaceStart)
        val prefix = text.substring(0, replaceStart)
        val suffix = text.substring(replaceEnd)
        val wrap = !insideMath
        val leadSpace =
            if (insideMath &&
                MathPaletteEditor.endsWithLatexCommandPublic(prefix) &&
                (entry.insert.firstOrNull()?.isLetter() == true || entry.insert.startsWith("\\"))
            ) {
                " "
            } else {
                ""
            }
        val trailSpace =
            if (insideMath &&
                entry.cursorOffset == entry.insert.length &&
                entry.insert.startsWith("\\") &&
                entry.insert.lastOrNull()?.isLetter() == true &&
                suffix.firstOrNull()?.isLetter() == true
            ) {
                " "
            } else {
                ""
            }
        val digitSafeTrailingSpace =
            if (wrap && suffix.firstOrNull()?.isDigit() == true) " " else ""
        val core = if (wrap) "$${entry.insert}$$digitSafeTrailingSpace" else "$leadSpace${entry.insert}$trailSpace"
        val caretShift = if (wrap) 1 else leadSpace.length
        val updated = prefix + core + suffix
        val newCaret = (replaceStart + caretShift + entry.cursorOffset).coerceIn(0, updated.length)
        return EditResult(updated, TextRange(newCaret), UndoEditKind.MACRO)
    }
}

internal object MathMruCatalog {
    val defaultFallbackIds: List<String> = listOf("frac", "sqrt", "sup", "sub", "sum")

    /**
     * Resolves MRU key IDs into at most [maxCount] distinct [MathKey] entries in recency order,
     * ignoring unknown or duplicate IDs. When [padWithDefaults] is true, fills remaining slots
     * up to [maxCount] with timeless STEM defaults (`frac`, `sqrt`, `sup`, `sub`, `sum`).
     */
    fun resolveMruKeys(
        mruIds: List<String>,
        maxCount: Int = 5,
        padWithDefaults: Boolean = true,
    ): List<MathKey> {
        val limit = maxCount.coerceAtLeast(0)
        if (limit == 0) return emptyList()
        val resolved = ArrayList<MathKey>(limit)
        val seenIds = HashSet<String>(limit * 2)
        for (id in mruIds) {
            if (resolved.size >= limit) break
            val key = MathPalette.findKeyById(id) ?: continue
            if (seenIds.add(key.id)) {
                resolved += key
            }
        }
        if (padWithDefaults && resolved.size < limit) {
            for (fallbackId in defaultFallbackIds) {
                if (resolved.size >= limit) break
                val key = MathPalette.findKeyById(fallbackId) ?: continue
                if (seenIds.add(key.id)) {
                    resolved += key
                }
            }
        }
        return resolved
    }

    fun recordUsage(
        existingIds: List<String>,
        keyId: String,
        maxStored: Int = 12,
    ): List<String> {
        if (MathPalette.findKeyById(keyId) == null) return existingIds.take(maxStored.coerceAtLeast(0))
        val limit = maxStored.coerceAtLeast(1)
        val out = ArrayList<String>(limit)
        out += keyId
        for (id in existingIds) {
            if (out.size >= limit) break
            if (id != keyId && MathPalette.findKeyById(id) != null) {
                out += id
            }
        }
        return out
    }
}

internal object MathPaletteEditor {
    private val envStartRegex = Regex("""\\begin\{[^}]+\}\s*""")
    private val commandNameRegex = Regex("""^\\[a-zA-Z]+""")
    private val activeEnvNames =
        setOf(
            "bmatrix",
            "pmatrix",
            "vmatrix",
            "matrix",
            "cases",
            "aligned",
            "align",
            "align*",
            "gather",
            "gathered",
            "Bmatrix",
            "Vmatrix",
            "smallmatrix",
        )
    private val envBeginTagRegex = Regex("""\\begin\{([a-zA-Z]+\*?)\}""")
    private val envEndTagRegex = Regex("""\\end\{([a-zA-Z]+\*?)\}""")

    private val knownLatexCommands: Set<String> by lazy {
        val catalogCommands =
            MathPalette.allKeysWithSecondaries
                .mapNotNull { commandNameRegex.find(it.insert)?.value }
        (catalogCommands + LatexMacroIndex.knownCommandHeads).toSet()
    }

    private fun fencedMathBodyBounds(
        text: String,
        span: MathSpan,
    ): Pair<Int, Int>? {
        if (span.kind != MathDelimKind.FENCED_MATH) return null
        val openBreak = text.indexOfAny(charArrayOf('\n', '\r'), span.outerStart)
        if (openBreak < 0 || openBreak >= span.outerEnd) return null
        val bodyLineStart =
            if (openBreak + 1 < text.length && text[openBreak] == '\r' && text[openBreak + 1] == '\n') {
                openBreak + 2
            } else {
                openBreak + 1
            }
        var endPos = span.outerEnd
        while (endPos > bodyLineStart && (text[endPos - 1] == '\n' || text[endPos - 1] == '\r')) {
            endPos--
        }
        val closeBreak =
            maxOf(
                text.lastIndexOf('\n', (endPos - 1).coerceAtLeast(0)),
                text.lastIndexOf('\r', (endPos - 1).coerceAtLeast(0)),
            )
        if (closeBreak < openBreak) return null
        val closingLineStart = closeBreak + 1
        return bodyLineStart to closingLineStart
    }

    internal fun findEditorSpan(
        text: String,
        caret: Int,
    ): MathSpan? {
        val pos = caret.coerceIn(0, text.length)
        MathSpanScanner.findActiveSpan(text, pos, editingMode = true)?.let { return it }
        return MathSpanScanner
            .scanSpans(text, editingCaret = pos)
            .firstOrNull { span ->
                val bounds = fencedMathBodyBounds(text, span) ?: return@firstOrNull false
                pos in bounds.first until bounds.second
            }
    }

    fun isInsideMath(
        text: String,
        caret: Int,
    ): Boolean = findEditorSpan(text, caret) != null

    fun activeMathSpan(
        text: String,
        caret: Int,
    ): String? {
        val span = findEditorSpan(text, caret) ?: return null
        return text.substring(span.innerStart, span.innerEnd).trim().ifEmpty { null }
    }

    internal fun endsWithLatexCommandPublic(prefix: String): Boolean = endsWithLatexCommand(prefix)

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

    internal fun computeTemplateCaretOffset(body: String): Int = templateCaretOffset(body)

    private fun templateCaretOffset(body: String): Int {
        val brackets = body.indexOf("[]")
        if (brackets >= 0) return brackets + 1
        val braces = body.indexOf("{}")
        if (braces >= 0) return braces + 1
        if (body == "\\left|\\right|") return "\\left|".length
        if (body == "\\left\\|\\right\\|") return "\\left\\|".length
        if (body == "\\left(\\right)") return "\\left(".length
        if (body == "\\left[\\right]") return "\\left[".length
        if (body == "\\left\\{\\right\\}") return "\\left\\{".length
        if (body == "\\langle \\rangle") return "\\langle ".length
        if (body == "\\lfloor \\rfloor") return "\\lfloor ".length
        if (body == "\\lceil \\rceil") return "\\lceil ".length
        val envMatch = envStartRegex.find(body)
        if (envMatch != null && envMatch.range.first == 0) {
            return envMatch.range.last + 1
        }
        return body.length
    }

    private fun spanContainingDelimiterCaret(
        text: String,
        spans: List<MathSpan>,
        caret: Int,
    ): Pair<MathSpan, Boolean>? {
        for (span in spans) {
            val fencedBounds = fencedMathBodyBounds(text, span)
            if (fencedBounds != null) {
                val (bodyStart, closingLineStart) = fencedBounds
                if (caret in (span.outerStart + 1) until bodyStart) return span to true
                if (caret in closingLineStart until span.outerEnd) return span to false
            } else {
                if (caret in (span.outerStart + 1) until span.innerStart) return span to true
                if (caret in (span.innerEnd + 1) until span.outerEnd) return span to false
            }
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

    private fun needsSpaceAfterClosedDollar(
        text: String,
        start: Int,
        inserted: String,
        insideMath: Boolean,
    ): Boolean =
        !insideMath &&
            inserted.firstOrNull()?.isDigit() == true &&
            start > 0 &&
            text[start - 1] == '$' &&
            MathSpanScanner.scanSpans(text, editingCaret = null).any {
                it.kind == MathDelimKind.INLINE_DOLLAR && it.outerEnd == start
            }

    private fun needsSpaceAfterCommand(
        text: String,
        start: Int,
        inserted: String,
        insideMath: Boolean,
    ): Boolean {
        if (!insideMath || inserted.length != 1 || !inserted[0].isLetter()) return false
        val prefixText = text.take(start)
        val cmdStart = latexCommandStart(prefixText) ?: return false
        val cmd = prefixText.substring(cmdStart, start)
        val extended = cmd + inserted
        return cmd in knownLatexCommands && knownLatexCommands.none { it.startsWith(extended) }
    }

    private fun isInsideTextCommand(
        text: String,
        caret: Int,
    ): Boolean {
        val searchStart = (caret - 128).coerceAtLeast(0)
        var i = caret - 1
        var depth = 0
        while (i >= searchStart) {
            val ch = text[i]
            if (ch == '}' && MathSpanScanner.isUnescapedAt(text, i)) {
                depth++
            } else if (ch == '{' && MathSpanScanner.isUnescapedAt(text, i)) {
                if (depth == 0) {
                    val before = text.substring(0, i)
                    return before.endsWith("\\text") && endsWithLatexCommand(before)
                }
                depth--
            }
            i--
        }
        return false
    }

    fun insertKey(
        value: TextFieldValue,
        key: MathKey,
    ): TextFieldValue {
        var start = value.selection.min.coerceIn(0, value.text.length)
        var end = value.selection.max.coerceIn(start, value.text.length)
        val initialSpans = MathSpanScanner.scanSpans(value.text, start)
        if (start == end) {
            val delimHit = spanContainingDelimiterCaret(value.text, initialSpans, start)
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
            val addSpace =
                needsSpaceAfterClosedDollar(value.text, start, key.insert, insideMath) ||
                    needsSpaceAfterCommand(value.text, start, key.insert, insideMath)
            val insertion = if (addSpace) " ${key.insert}" else key.insert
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

                    raw == "\\sqrt[]{}" -> {
                        val filled = "\\sqrt[]{$selected}"
                        filled to "\\sqrt[".length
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

                    raw == "\\left\\|\\right\\|" -> {
                        val wrapped = "\\left\\|$selected\\right\\|"
                        wrapped to wrapped.length
                    }

                    raw == "\\langle \\rangle" -> {
                        val wrapped = "\\langle $selected\\rangle"
                        wrapped to wrapped.length
                    }

                    raw == "\\lfloor \\rfloor" -> {
                        val wrapped = "\\lfloor $selected\\rfloor"
                        wrapped to wrapped.length
                    }

                    raw == "\\lceil \\rceil" -> {
                        val wrapped = "\\lceil $selected\\rceil"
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
        val digitSafeAfterWrap =
            if (wrap && suffix.firstOrNull()?.isDigit() == true) " " else ""

        val core = if (wrap) "$$body$$digitSafeAfterWrap" else "$leadSpace$body$trailSpace"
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
                return exitInlineTrailingSpace(text, enclosing, enclosing.outerEnd)
            }
            // Partially crossing a span delimiter would corrupt pairing; jump to outerEnd cleanly.
            val crossed = partiallyCrossedSpan(spans, start, end)
            if (crossed != null) {
                return exitInlineTrailingSpace(text, crossed, crossed.outerEnd)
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
            val postSep =
                if (charAfterClose == '$' || (!multiline && charAfterClose?.isDigit() == true)) " " else ""
            val wrapped = "$leadWs$preSep$delim$core$delim$postSep$trailWs"
            val updated = text.take(start) + wrapped + text.substring(end)
            val endPos = start + leadWs.length + preSep.length + delim.length * 2 + core.length
            return TextFieldValue(updated, TextRange(endPos))
        }

        // Guard 2-char delimiters (\( \)), \[ \], $$, fenced headers) so toggling cannot split them.
        val delimHit = spanContainingDelimiterCaret(text, spans, start)
        if (delimHit != null) {
            return exitInlineTrailingSpace(text, delimHit.first, delimHit.first.outerEnd)
        }

        val span = findEditorSpan(text, start)
        if (span != null) {
            if (span.innerStart == span.innerEnd && span.outerEnd > span.innerEnd) {
                val updated = text.take(span.outerStart) + text.substring(span.outerEnd)
                return TextFieldValue(updated, TextRange(span.outerStart))
            }
            return exitInlineTrailingSpace(text, span, span.outerEnd)
        }
        val leadSpace = if (start > 0 && text[start - 1] == '$') " " else ""
        val trailSpace = if (end < text.length && (text[end] == '$' || text[end].isDigit())) " " else ""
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

    private fun graphemePreceding(
        text: String,
        offset: Int,
    ): Int {
        val clamped = offset.coerceIn(0, text.length)
        if (clamped == 0) return 0
        val bi = BreakIterator.getCharacterInstance()
        bi.setText(text)
        val prev = bi.preceding(clamped)
        return if (prev == BreakIterator.DONE) 0 else prev
    }

    private fun graphemeFollowing(
        text: String,
        offset: Int,
    ): Int {
        val clamped = offset.coerceIn(0, text.length)
        if (clamped >= text.length) return text.length
        val bi = BreakIterator.getCharacterInstance()
        bi.setText(text)
        val next = bi.following(clamped)
        return if (next == BreakIterator.DONE) text.length else next
    }

    fun moveLeft(value: TextFieldValue): TextFieldValue = moveCaret(value, -1)

    fun moveRight(value: TextFieldValue): TextFieldValue = moveCaret(value, 1)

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
        val initial = value.selection.end.coerceIn(0, text.length)
        var target = initial
        if (delta < 0) {
            repeat(-delta) {
                if (target > 0) target = graphemePreceding(text, target)
            }
        } else if (delta > 0) {
            repeat(delta) {
                if (target < text.length) target = graphemeFollowing(text, target)
            }
            val exitedSpan =
                findEditorSpan(text, initial)?.takeIf {
                    it.kind == MathDelimKind.INLINE_DOLLAR && initial <= it.innerEnd && target >= it.outerEnd
                }
            if (exitedSpan != null) {
                return exitInlineTrailingSpace(text, exitedSpan, target)
            }
        }
        return value.copy(selection = TextRange(target.coerceIn(0, text.length)))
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
        val span = findEditorSpan(text, cur) ?: return value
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

        // `\sqrt[n]{x}` index `]` -> jump straight into `{x}`
        var bracketSearch = cur
        while (bracketSearch < limit) {
            val bracketIdx = text.indexOf(']', bracketSearch)
            if (bracketIdx < 0 || bracketIdx >= limit) break
            if (MathSpanScanner.isUnescapedAt(text, bracketIdx) &&
                bracketIdx + 1 < limit &&
                text[bracketIdx + 1] == '{'
            ) {
                candidates += bracketIdx to (bracketIdx + 2)
                break
            }
            bracketSearch = bracketIdx + 1
        }

        for (closingDelim in arrayOf(
            "\\right\\|",
            "\\right|",
            "\\right)",
            "\\right]",
            "\\right\\}",
            "\\rangle",
            "\\rfloor",
            "\\rceil",
        )) {
            var delimSearch = cur
            while (delimSearch < limit) {
                val delimIdx = text.indexOf(closingDelim, delimSearch)
                if (delimIdx < 0 || delimIdx >= limit) break
                if (MathSpanScanner.isUnescapedAt(text, delimIdx)) {
                    var pos = delimIdx + closingDelim.length
                    if (pos == span.innerEnd && span.outerEnd > span.innerEnd) {
                        pos = span.outerEnd
                    }
                    candidates += delimIdx to pos
                    break
                }
                delimSearch = delimIdx + 1
            }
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

        var rowSearch = cur
        while (rowSearch < limit) {
            val rowBreakIdx = text.indexOf("\\\\", rowSearch)
            if (rowBreakIdx < 0 || rowBreakIdx >= limit) break
            if (MathSpanScanner.isUnescapedAt(text, rowBreakIdx)) {
                var pos = rowBreakIdx + 2
                if (pos < limit && text[pos] == ' ') pos++
                candidates += rowBreakIdx to pos
                break
            }
            rowSearch = rowBreakIdx + 1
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
        val target = (if (best <= cur && cur < span.outerEnd) span.outerEnd else best).coerceIn(0, text.length)
        if (target >= span.outerEnd && span.kind == MathDelimKind.INLINE_DOLLAR) {
            return exitInlineTrailingSpace(text, span, target)
        }
        return value.copy(selection = TextRange(target))
    }

    internal fun exitInlineTrailingSpace(
        text: String,
        span: MathSpan,
        exitCaret: Int,
    ): TextFieldValue {
        val clampedExit = exitCaret.coerceIn(0, text.length)
        if (span.kind != MathDelimKind.INLINE_DOLLAR || clampedExit < span.outerEnd) {
            return TextFieldValue(text, TextRange(clampedExit))
        }
        var trimEnd = span.innerEnd
        while (trimEnd > span.innerStart &&
            text[trimEnd - 1] == ' ' &&
            MathSpanScanner.isUnescapedAt(text, trimEnd - 1)
        ) {
            trimEnd--
        }
        if (trimEnd == span.innerEnd || trimEnd == span.innerStart) {
            return TextFieldValue(text, TextRange(clampedExit))
        }
        val removed = span.innerEnd - trimEnd
        val updated = text.take(trimEnd) + text.substring(span.innerEnd)
        val adjustedCaret = (clampedExit - removed).coerceIn(0, updated.length)
        return TextFieldValue(updated, TextRange(adjustedCaret))
    }

    private fun matchingOpenBrace(
        text: String,
        closeIdx: Int,
    ): Int {
        if (closeIdx < 0 || closeIdx >= text.length || text[closeIdx] != '}') return -1
        var depth = 0
        var i = closeIdx
        while (i >= 0) {
            if (text[i] == '}' && MathSpanScanner.isUnescapedAt(text, i)) {
                depth++
            } else if (text[i] == '{' && MathSpanScanner.isUnescapedAt(text, i)) {
                depth--
                if (depth == 0) return i
            }
            i--
        }
        return -1
    }

    private fun tryEmptyTemplateBackspace(
        text: String,
        start: Int,
    ): TextFieldValue? {
        if (start <= 0 || start > text.length) return null

        // Empty delimiter templates: \left|\right|, \left\|\right\|, \left(\right), \left[\right], \left\{\right\}, \langle \rangle, \lfloor \rfloor, \lceil \rceil
        val delimPairs =
            listOf(
                "\\left\\|" to "\\right\\|",
                "\\left|" to "\\right|",
                "\\left(" to "\\right)",
                "\\left[" to "\\right]",
                "\\left\\{" to "\\right\\}",
                "\\langle " to "\\rangle",
                "\\lfloor " to "\\rfloor",
                "\\lceil " to "\\rceil",
            )
        for ((open, close) in delimPairs) {
            if (start >= open.length &&
                text.regionMatches(start - open.length, open, 0, open.length) &&
                MathSpanScanner.isUnescapedAt(text, start - open.length) &&
                text.startsWith(close, start)
            ) {
                val delFrom = start - open.length
                val delTo = start + close.length
                return TextFieldValue(text.take(delFrom) + text.substring(delTo), TextRange(delFrom))
            }
        }

        // Empty `^{|}` or `_{|}` (including `\cmd_{}^{}` two-slot forms)
        if (start >= 2 &&
            (text[start - 2] == '^' || text[start - 2] == '_') &&
            text[start - 1] == '{' &&
            start < text.length &&
            text[start] == '}' &&
            MathSpanScanner.isUnescapedAt(text, start - 2)
        ) {
            val beforeSub = text.substring(0, start - 2)
            val cmdStart = latexCommandStart(beforeSub)
            if (text[start - 2] == '_' &&
                cmdStart != null &&
                text.startsWith("}^{}", start)
            ) {
                val delTo = start + "}^{}".length
                return TextFieldValue(text.take(cmdStart) + text.substring(delTo), TextRange(cmdStart))
            }
            if (text[start - 2] == '^' &&
                beforeSub.endsWith("}") &&
                MathSpanScanner.isUnescapedAt(beforeSub, beforeSub.length - 1)
            ) {
                val subCloseIdx = beforeSub.length - 1
                val subOpenIdx = matchingOpenBrace(beforeSub, subCloseIdx)
                if (subOpenIdx > 0 &&
                    beforeSub[subOpenIdx - 1] == '_' &&
                    MathSpanScanner.isUnescapedAt(beforeSub, subOpenIdx - 1)
                ) {
                    val prefixBeforeSub = beforeSub.substring(0, subOpenIdx - 1)
                    val subCmdStart = latexCommandStart(prefixBeforeSub)
                    if (subCmdStart != null) {
                        val subContent = beforeSub.substring(subOpenIdx + 1, subCloseIdx)
                        if (subContent.isEmpty()) {
                            return TextFieldValue(
                                text.take(subCmdStart) + text.substring(start + 1),
                                TextRange(subCmdStart),
                            )
                        }
                        // Step back into non-empty subscript slot `_{content|}^{}`
                        return TextFieldValue(text, TextRange(subCloseIdx))
                    }
                }
            }
            return TextFieldValue(text.take(start - 2) + text.substring(start + 1), TextRange(start - 2))
        }

        // Empty `\sqrt[|]{}` or `\sqrt[n]{|}`
        if (start >= "\\sqrt[".length &&
            text.regionMatches(start - "\\sqrt[".length, "\\sqrt[", 0, "\\sqrt[".length) &&
            MathSpanScanner.isUnescapedAt(text, start - "\\sqrt[".length) &&
            text.startsWith("]{}", start)
        ) {
            val delFrom = start - "\\sqrt[".length
            val delTo = start + "]{}".length
            return TextFieldValue(text.take(delFrom) + text.substring(delTo), TextRange(delFrom))
        }
        if (start >= 2 &&
            text[start - 1] == '{' &&
            text[start - 2] == ']' &&
            start < text.length &&
            text[start] == '}'
        ) {
            val openIdx = text.lastIndexOf("\\sqrt[", start - 2)
            if (openIdx >= 0 && MathSpanScanner.isUnescapedAt(text, openIdx)) {
                val idxContent = text.substring(openIdx + "\\sqrt[".length, start - 2)
                if (!idxContent.contains(']') && !idxContent.contains('\n')) {
                    return if (idxContent.isEmpty()) {
                        TextFieldValue(text.take(openIdx) + text.substring(start + 1), TextRange(openIdx))
                    } else {
                        TextFieldValue(text, TextRange(start - 2))
                    }
                }
            }
        }

        // Empty `\cmd{|}` or `\cmd{|}{}` or `\cmd{a}{|}`
        if (start >= 1 &&
            text[start - 1] == '{' &&
            MathSpanScanner.isUnescapedAt(text, start - 1) &&
            start < text.length &&
            text[start] == '}'
        ) {
            val beforeBrace = text.substring(0, start - 1)
            val cmdStart = latexCommandStart(beforeBrace)
            if (cmdStart != null && MathSpanScanner.isUnescapedAt(text, cmdStart)) {
                return if (text.startsWith("}{}", start)) {
                    TextFieldValue(text.take(cmdStart) + text.substring(start + 3), TextRange(cmdStart))
                } else {
                    TextFieldValue(text.take(cmdStart) + text.substring(start + 1), TextRange(cmdStart))
                }
            }
            if (beforeBrace.endsWith("}") && MathSpanScanner.isUnescapedAt(beforeBrace, beforeBrace.length - 1)) {
                val firstClose = beforeBrace.length - 1
                val firstOpen = matchingOpenBrace(beforeBrace, firstClose)
                if (firstOpen > 0) {
                    val cmdBeforeFirst = beforeBrace.substring(0, firstOpen)
                    val twoArgCmdStart = latexCommandStart(cmdBeforeFirst)
                    if (twoArgCmdStart != null && MathSpanScanner.isUnescapedAt(text, twoArgCmdStart)) {
                        val firstContent = beforeBrace.substring(firstOpen + 1, firstClose)
                        return if (firstContent.isEmpty()) {
                            TextFieldValue(
                                text.take(twoArgCmdStart) + text.substring(start + 1),
                                TextRange(twoArgCmdStart),
                            )
                        } else {
                            TextFieldValue(text, TextRange(firstClose))
                        }
                    }
                }
            }
        }

        // Empty `\begin{env}...\end{env}` with no content besides whitespace, `&`, `=`, `\\`
        val env = activeMathEnv(text, TextRange(start))
        if (env != null) {
            val body = text.substring(env.bodyStart, env.bodyEnd)
            val hasPayload =
                body
                    .replace("\\\\", "")
                    .any { !it.isWhitespace() && it != '&' && it != '=' }
            if (!hasPayload && start <= env.bodyStart + 1) {
                return TextFieldValue(text.take(env.beginStart) + text.substring(env.endEnd), TextRange(env.beginStart))
            }
        }

        return null
    }

    fun backspaceSmartPair(value: TextFieldValue): TextFieldValue = backspace(value)

    fun backspace(value: TextFieldValue): TextFieldValue {
        val text = value.text
        val start = value.selection.min.coerceIn(0, text.length)
        val end = value.selection.max.coerceIn(start, text.length)
        if (start != end) {
            return TextFieldValue(text.take(start) + text.substring(end), TextRange(start))
        }
        if (start == 0) return value

        // If caret landed inside a grapheme cluster or surrogate pair, remove the whole cluster cleanly.
        val bi = BreakIterator.getCharacterInstance()
        bi.setText(text)
        if (!bi.isBoundary(start)) {
            val clusterStart = graphemePreceding(text, start)
            val clusterEnd = graphemeFollowing(text, clusterStart)
            return TextFieldValue(text.take(clusterStart) + text.substring(clusterEnd), TextRange(clusterStart))
        }

        val activeSpan = findEditorSpan(text, start)
        val insideMath = activeSpan != null

        // Empty `$$|$$` display math deletes all four `$` atomically.
        if (activeSpan != null &&
            activeSpan.kind == MathDelimKind.DISPLAY_DOLLAR &&
            activeSpan.innerStart == start &&
            activeSpan.innerEnd == start &&
            activeSpan.outerEnd - activeSpan.outerStart == 4
        ) {
            return TextFieldValue(
                text.take(activeSpan.outerStart) + text.substring(activeSpan.outerEnd),
                TextRange(activeSpan.outerStart),
            )
        }

        // Empty `$|$` pair inside math deletes both delimiters atomically (checking unescaped `$`).
        if (insideMath &&
            start < text.length &&
            text[start - 1] == '$' &&
            text[start] == '$' &&
            MathSpanScanner.isUnescapedAt(text, start - 1)
        ) {
            return TextFieldValue(text.take(start - 1) + text.substring(start + 1), TextRange(start - 1))
        }

        // Empty `\(|\)` or `\[|\]` pair inside math deletes both delimiters atomically (checking unescaped `\`).
        if (insideMath &&
            start >= 2 &&
            start + 2 <= text.length &&
            text[start - 2] == '\\' &&
            text[start] == '\\' &&
            MathSpanScanner.isUnescapedAt(text, start - 2) &&
            MathSpanScanner.isUnescapedAt(text, start) &&
            (
                (text[start - 1] == '(' && text[start + 1] == ')') ||
                    (text[start - 1] == '[' && text[start + 1] == ']')
            )
        ) {
            return TextFieldValue(text.take(start - 2) + text.substring(start + 2), TextRange(start - 2))
        }

        // Empty template slots (`\frac{}{}`, `\sqrt{}`, `\sqrt[]{}`, `\text{}`, `\left\|\right\|`, `^{}`, etc.).
        if (insideMath) {
            tryEmptyTemplateBackspace(text, start)?.let { return it }
        }

        // Empty smart pairs `(|)`, `[|]`, `{|}`, `"|"`, and `` `|` `` (outside math) delete both characters cleanly.
        if (start < text.length && MathSpanScanner.isUnescapedAt(text, start - 1)) {
            val prev = text[start - 1]
            val next = text[start]
            if ((prev == '(' && next == ')') ||
                (prev == '[' && next == ']') ||
                (prev == '{' && next == '}') ||
                (prev == '"' && next == '"') ||
                (!insideMath && prev == '`' && next == '`')
            ) {
                return TextFieldValue(text.take(start - 1) + text.substring(start + 1), TextRange(start - 1))
            }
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

        val deleteFrom = graphemePreceding(text, start)
        return TextFieldValue(text.take(deleteFrom) + text.substring(start), TextRange(deleteFrom))
    }

    fun insertNewline(value: TextFieldValue): TextFieldValue = insertNewline(value.text, value.selection)

    fun insertNewline(
        text: String,
        selection: TextRange,
    ): TextFieldValue {
        val start = selection.min.coerceIn(0, text.length)
        val end = selection.max.coerceIn(start, text.length)
        val span = findEditorSpan(text, start)
        if (span != null &&
            (span.kind == MathDelimKind.INLINE_DOLLAR || span.kind == MathDelimKind.PAREN) &&
            start >= span.innerStart &&
            end <= span.innerEnd
        ) {
            if (start == end &&
                start == span.innerEnd &&
                span.outerEnd <= text.length &&
                activeMathEnv(text, TextRange(start)) == null
            ) {
                val updated = text.take(span.outerEnd) + "\n" + text.substring(span.outerEnd)
                return TextFieldValue(updated, TextRange(span.outerEnd + 1))
            }
            if (start == end &&
                start == span.innerStart &&
                span.closed &&
                activeMathEnv(text, TextRange(start)) == null
            ) {
                val updated = text.take(span.outerStart) + "\n" + text.substring(span.outerStart)
                return TextFieldValue(updated, TextRange(span.innerStart + 1))
            }
            if (activeMathEnv(text, TextRange(start)) != null || start > span.innerStart) {
                // Inline `$...$` / `\(...\)` cannot span newlines; promote to display delimiters so the env stays valid.
                val openReplacement = "$$"
                val closeReplacement = "$$"
                val prefixBeforeSpan = text.substring(0, span.outerStart)
                val innerBefore = text.substring(span.innerStart, start)
                val innerAfter = text.substring(end, span.innerEnd)
                val suffixAfterSpan = text.substring(span.outerEnd)
                val updated =
                    buildString {
                        append(prefixBeforeSpan)
                        append(openReplacement)
                        append(innerBefore)
                        append('\n')
                        append(innerAfter)
                        append(closeReplacement)
                        append(suffixAfterSpan)
                    }
                val caretOffset = prefixBeforeSpan.length + openReplacement.length + innerBefore.length + 1
                return TextFieldValue(updated, TextRange(caretOffset))
            }
        }
        val updated = text.take(start) + "\n" + text.substring(end)
        return TextFieldValue(updated, TextRange(start + 1))
    }

    fun insertSmartPunctuation(
        value: TextFieldValue,
        punct: String,
    ): TextFieldValue = insertSmartPunctuation(value.text, value.selection, punct)

    fun insertSmartPunctuation(
        text: String,
        selection: TextRange,
        punct: Char,
    ): TextFieldValue = insertSmartPunctuation(text, selection, punct.toString())

    fun insertSmartPunctuation(
        text: String,
        selection: TextRange,
        punct: String,
    ): TextFieldValue {
        val start = selection.min.coerceIn(0, text.length)
        val end = selection.max.coerceIn(start, text.length)
        if (start != end || punct.length != 1 || punct[0] !in charArrayOf('.', ',', '?', '!', ':', ';')) {
            val updated = text.take(start) + punct + text.substring(end)
            return TextFieldValue(updated, TextRange(start + punct.length))
        }
        if (isInsideMath(text, start) || isInsideInlineBacktickCode(text, start)) {
            val updated = text.take(start) + punct + text.substring(end)
            return TextFieldValue(updated, TextRange(start + 1))
        }
        if (start >= 2 && text[start - 1] == ' ' && !text[start - 2].isWhitespace()) {
            val beforeSpace = text.substring(0, start - 1)
            val prevChar = text[start - 2]
            val afterMacro = endsWithLatexCommand(beforeSpace) || beforeSpace.endsWith("\\begin")
            val validPrev =
                prevChar.isLetterOrDigit() ||
                    prevChar in charArrayOf(')', ']', '}', '"', '\'', '$')
            if (!afterMacro && validPrev) {
                val afterCursor = text.substring(end)
                val trailingSpace = if (afterCursor.startsWith(" ")) "" else " "
                val updated = beforeSpace + punct + trailingSpace + afterCursor
                val caretOffset = beforeSpace.length + 1 + trailingSpace.length
                return TextFieldValue(updated, TextRange(caretOffset))
            }
        }
        val updated = text.take(start) + punct + text.substring(end)
        return TextFieldValue(updated, TextRange(start + 1))
    }

    private fun isInsideInlineBacktickCode(
        text: String,
        caret: Int,
    ): Boolean {
        val lineStart =
            maxOf(
                text.lastIndexOf('\n', (caret - 1).coerceAtLeast(0)),
                text.lastIndexOf('\r', (caret - 1).coerceAtLeast(0)),
            ) + 1
        var i = lineStart
        var openTickLen = 0
        while (i < caret) {
            if (text[i] == '`' && MathSpanScanner.isUnescapedAt(text, i)) {
                var len = 0
                while (i + len < caret && text[i + len] == '`') len++
                openTickLen =
                    if (openTickLen == 0) {
                        len
                    } else if (len == openTickLen) {
                        0
                    } else {
                        openTickLen
                    }
                i += len
            } else {
                i++
            }
        }
        return openTickLen > 0
    }

    fun insertSmartPair(
        value: TextFieldValue,
        ch: Char,
    ): TextFieldValue = insertSmartPair(value.text, value.selection, ch)

    fun insertSmartPair(
        text: String,
        selection: TextRange,
        ch: Char,
    ): TextFieldValue {
        val start = selection.min.coerceIn(0, text.length)
        val end = selection.max.coerceIn(start, text.length)
        val insideMath = isInsideMath(text, start)
        val closeForOpen =
            when (ch) {
                '(' -> ')'
                '[' -> ']'
                '{' -> '}'
                '"' -> '"'
                '`' -> if (!insideMath) '`' else null
                else -> null
            }

        if (start != end) {
            if (closeForOpen != null) {
                val selected = text.substring(start, end)
                val wrapped = "$ch$selected$closeForOpen"
                val updated = text.take(start) + wrapped + text.substring(end)
                return TextFieldValue(updated, TextRange(start + wrapped.length))
            }
            val updated = text.take(start) + ch + text.substring(end)
            return TextFieldValue(updated, TextRange(start + 1))
        }

        val lineStart =
            maxOf(
                text.lastIndexOf('\n', (start - 1).coerceAtLeast(0)),
                text.lastIndexOf('\r', (start - 1).coerceAtLeast(0)),
            ) + 1
        var unescapedQuotesBefore = 0
        var unescapedTicksBefore = 0
        for (i in lineStart until start) {
            if (text[i] == '"' && MathSpanScanner.isUnescapedAt(text, i)) unescapedQuotesBefore++
            if (text[i] == '`' && MathSpanScanner.isUnescapedAt(text, i)) unescapedTicksBefore++
        }

        // Overtype-skip when typing a closing delimiter right before the matching closing char.
        if ((ch in charArrayOf(')', ']', '}', '"') || (ch == '`' && !insideMath)) &&
            start < text.length &&
            text[start] == ch &&
            MathSpanScanner.isUnescapedAt(text, start) &&
            (ch != '"' || unescapedQuotesBefore % 2 == 1) &&
            (ch != '`' || unescapedTicksBefore % 2 == 1)
        ) {
            return TextFieldValue(text, TextRange(start + 1))
        }

        if (closeForOpen != null) {
            val precededByBackslash =
                start > 0 && text[start - 1] == '\\' && MathSpanScanner.isUnescapedAt(text, start - 1)
            if (precededByBackslash) {
                val updated = text.take(start) + ch + text.substring(end)
                return TextFieldValue(updated, TextRange(start + 1))
            }
            if (ch == '"' || ch == '`') {
                val unescapedBefore = if (ch == '"') unescapedQuotesBefore else unescapedTicksBefore
                val prevIsWordOrDigit = start > 0 && text[start - 1].isLetterOrDigit()
                val nextBlocksAutoClose =
                    start < text.length &&
                        !text[start].isWhitespace() &&
                        text[start] !in charArrayOf(')', ']', '}', ',', '.', ';', ':', '$')
                if (unescapedBefore % 2 == 1 || prevIsWordOrDigit || nextBlocksAutoClose) {
                    val updated = text.take(start) + ch + text.substring(end)
                    return TextFieldValue(updated, TextRange(start + 1))
                }
            } else {
                val nextAllowsAutoClose =
                    start == text.length ||
                        text[start].isWhitespace() ||
                        text[start] in charArrayOf(')', ']', '}', '$', ',', '.', ';', ':')
                if (!nextAllowsAutoClose) {
                    val updated = text.take(start) + ch + text.substring(end)
                    return TextFieldValue(updated, TextRange(start + 1))
                }
            }
            val updated = text.take(start) + ch + closeForOpen + text.substring(end)
            return TextFieldValue(updated, TextRange(start + 1))
        }

        val updated = text.take(start) + ch + text.substring(end)
        return TextFieldValue(updated, TextRange(start + 1))
    }

    fun insertCodeFence(value: TextFieldValue): TextFieldValue {
        val text = value.text
        var start = value.selection.min.coerceIn(0, text.length)
        var end = value.selection.max.coerceIn(start, text.length)
        if (start == end) {
            findEditorSpan(text, start)?.let { span ->
                start = span.outerEnd
                end = span.outerEnd
            }
        }
        val leadNl = if (start > 0 && text[start - 1] != '\n' && text[start - 1] != '\r') "\n" else ""
        val trailNl = if (end < text.length && text[end] != '\n' && text[end] != '\r') "\n" else ""
        if (start != end) {
            val selected = text.substring(start, end)
            val body = "$leadNl```\n$selected\n```$trailNl"
            val updated = text.take(start) + body + text.substring(end)
            val caret = start + leadNl.length + 4 + selected.length
            return TextFieldValue(updated, TextRange(caret))
        }
        val fence = "$leadNl```\n\n```$trailNl"
        val updated = text.take(start) + fence + text.substring(end)
        val caret = start + leadNl.length + 4
        return TextFieldValue(updated, TextRange(caret))
    }

    fun matchingDelimiterPair(
        text: String,
        caret: Int,
    ): Pair<Int, Int>? {
        if (text.isEmpty()) return null
        val pos = caret.coerceIn(0, text.length)
        val candidateIndices =
            buildList {
                if (pos > 0) add(pos - 1)
                if (pos < text.length) add(pos)
            }
        for (idx in candidateIndices) {
            val ch = text[idx]
            if (!MathSpanScanner.isUnescapedAt(text, idx)) continue
            when (ch) {
                '(', '[', '{' -> {
                    val close =
                        when (ch) {
                            '(' -> ')'
                            '[' -> ']'
                            else -> '}'
                        }
                    val match = findMatchingForward(text, idx, ch, close)
                    if (match >= 0) return idx to match
                }

                ')', ']', '}' -> {
                    val open =
                        when (ch) {
                            ')' -> '('
                            ']' -> '['
                            else -> '{'
                        }
                    val match = findMatchingBackward(text, idx, open, ch)
                    if (match >= 0) return match to idx
                }
            }
        }
        val span =
            findEditorSpan(text, pos)
                ?: MathSpanScanner.scanSpans(text, editingCaret = pos).firstOrNull {
                    (it.kind == MathDelimKind.INLINE_DOLLAR || it.kind == MathDelimKind.DISPLAY_DOLLAR) &&
                        (pos == it.outerStart || pos == it.outerEnd)
                }
        if (span != null &&
            (span.kind == MathDelimKind.INLINE_DOLLAR || span.kind == MathDelimKind.DISPLAY_DOLLAR) &&
            span.outerEnd > span.outerStart + 1
        ) {
            return span.outerStart to (span.outerEnd - 1)
        }
        return null
    }

    private fun findMatchingForward(
        text: String,
        openIdx: Int,
        openChar: Char,
        closeChar: Char,
    ): Int {
        var depth = 0
        val limit = (openIdx + MAX_INLINE_MATH_SCAN * 4).coerceAtMost(text.length)
        var i = openIdx
        while (i < limit) {
            val c = text[i]
            if ((c == openChar || c == closeChar) && MathSpanScanner.isUnescapedAt(text, i)) {
                if (c == openChar) {
                    depth++
                } else {
                    depth--
                    if (depth == 0) return i
                }
            }
            i++
        }
        return -1
    }

    private fun findMatchingBackward(
        text: String,
        closeIdx: Int,
        openChar: Char,
        closeChar: Char,
    ): Int {
        var depth = 0
        val floor = (closeIdx - MAX_INLINE_MATH_SCAN * 4).coerceAtLeast(0)
        var i = closeIdx
        while (i >= floor) {
            val c = text[i]
            if ((c == openChar || c == closeChar) && MathSpanScanner.isUnescapedAt(text, i)) {
                if (c == closeChar) {
                    depth++
                } else {
                    depth--
                    if (depth == 0) return i
                }
            }
            i--
        }
        return -1
    }

    private val mathShorthands: List<Pair<String, String>> =
        listOf(
            "..." to "\\ldots ",
            "|->" to "\\mapsto ",
            "===" to "\\equiv ",
            "=/=" to "\\neq ",
            "->" to "\\to ",
            "<-" to "\\leftarrow ",
            "=>" to "\\Rightarrow ",
            "<=" to "\\leq ",
            ">=" to "\\geq ",
            "!=" to "\\neq ",
            "+-" to "\\pm ",
            "-+" to "\\mp ",
            "~=" to "\\approx ",
            "~~" to "\\approx ",
            "<<" to "\\ll ",
            ">>" to "\\gg ",
            "|-" to "\\vdash ",
            "|=" to "\\models ",
        )

    private val shorthandUpgrades: List<Triple<String, String, String>> =
        listOf(
            // (existingPrefixBeforeCaret, triggerChar) -> (replacement, displayTrigger)
            Triple("\\leftarrow ", "<->", "\\leftrightarrow "),
            Triple("\\leq ", "<=>", "\\Leftrightarrow "),
            Triple("\\vdash ", "|->", "\\mapsto "),
        )

    fun insertMathKeyWithSmart(
        value: TextFieldValue,
        key: MathKey,
    ): ShorthandOutcome {
        if (!key.isRaw) return ShorthandOutcome.Plain(insertKey(value, key))
        val token = key.insert
        if (token.length == 1) {
            val ch = token[0]
            if (ch in charArrayOf('(', '[', '"', ')', ']')) {
                var target = value
                if (value.selection.collapsed) {
                    val pos = value.selection.min.coerceIn(0, value.text.length)
                    val spans = MathSpanScanner.scanSpans(value.text, pos)
                    spanContainingDelimiterCaret(value.text, spans, pos)?.let { (span, isOpening) ->
                        val snapped = if (isOpening) span.innerStart else span.outerEnd
                        target = value.copy(selection = TextRange(snapped))
                    }
                }
                return ShorthandOutcome.Plain(insertSmartPair(target, ch))
            }
            if (ch in charArrayOf('<', '>', '.', '!', '-', '+', '=')) {
                return insertRawWithShorthand(value, token)
            }
        }
        return ShorthandOutcome.Plain(insertKey(value, key))
    }

    fun insertRawWithShorthand(
        value: TextFieldValue,
        raw: String,
    ): ShorthandOutcome = insertRawWithShorthand(value.text, value.selection, raw)

    fun insertRawWithShorthand(
        text: String,
        selection: TextRange,
        raw: String,
    ): ShorthandOutcome {
        if (raw.isEmpty()) return ShorthandOutcome.Plain(TextFieldValue(text, selection))
        var start = selection.min.coerceIn(0, text.length)
        var end = selection.max.coerceIn(start, text.length)
        if (start == end) {
            val initialSpans = MathSpanScanner.scanSpans(text, start)
            spanContainingDelimiterCaret(text, initialSpans, start)?.let { (span, isOpening) ->
                val snapped = if (isOpening) span.innerStart else span.outerEnd
                start = snapped
                end = snapped
            }
        }
        val insideMath = isInsideMath(text, start)
        val addSpace =
            needsSpaceAfterClosedDollar(text, start, raw, insideMath) ||
                needsSpaceAfterCommand(text, start, raw, insideMath)
        val insertion = if (addSpace) " $raw" else raw
        val literalText = text.take(start) + insertion + text.substring(end)
        val literalCaret = start + insertion.length
        val literalState = TextFieldValue(literalText, TextRange(literalCaret))

        if (!insideMath || start != end || addSpace || isInsideTextCommand(text, start)) {
            return ShorthandOutcome.Plain(literalState)
        }

        if (raw == ">") {
            val beforeCaret = text.substring(0, start)
            for ((existingPrefix, displayTrigger, upgradedReplacement) in shorthandUpgrades) {
                if (beforeCaret.endsWith(existingPrefix)) {
                    val prefixStart = start - existingPrefix.length
                    if (MathSpanScanner.isUnescapedAt(beforeCaret, prefixStart)) {
                        val upgradedText =
                            text.take(prefixStart) + upgradedReplacement + text.substring(end)
                        val upgradedCaret = prefixStart + upgradedReplacement.length
                        return ShorthandOutcome.Expanded(
                            result = TextFieldValue(upgradedText, TextRange(upgradedCaret)),
                            preExpansionLiteral = literalState,
                            trigger = displayTrigger,
                            replacement = upgradedReplacement,
                        )
                    }
                }
            }
        }

        for ((trigger, replacement) in mathShorthands) {
            val trigStart = literalCaret - trigger.length
            if (trigStart < 0) continue
            if (!literalText.regionMatches(trigStart, trigger, 0, trigger.length)) continue
            if (trigStart > 0 &&
                literalText[trigStart - 1] == '\\' &&
                MathSpanScanner.isUnescapedAt(literalText, trigStart - 1)
            ) {
                continue
            }
            val expandedText = literalText.take(trigStart) + replacement + literalText.substring(literalCaret)
            val expandedCaret = trigStart + replacement.length
            return ShorthandOutcome.Expanded(
                result = TextFieldValue(expandedText, TextRange(expandedCaret)),
                preExpansionLiteral = literalState,
                trigger = trigger,
                replacement = replacement,
            )
        }
        return ShorthandOutcome.Plain(literalState)
    }

    fun activeMathEnv(
        text: String,
        caret: Int,
    ): ActiveMathEnv? = activeMathEnv(text, TextRange(caret))

    fun activeMathEnv(
        text: String,
        selection: TextRange,
    ): ActiveMathEnv? {
        val pos = selection.min.coerceIn(0, text.length)
        val span = findEditorSpan(text, pos) ?: return null
        val stack = ArrayList<Triple<String, Int, Int>>()
        var i = span.innerStart
        var best: ActiveMathEnv? = null
        while (i < span.innerEnd) {
            if (text[i] == '\\' && MathSpanScanner.isUnescapedAt(text, i)) {
                if (text.startsWith("\\begin{", i)) {
                    val m = envBeginTagRegex.matchAt(text, i)
                    if (m != null) {
                        val name = m.groupValues[1]
                        val bodyStart = m.range.last + 1
                        stack += Triple(name, i, bodyStart)
                        i = bodyStart
                        continue
                    }
                } else if (text.startsWith("\\end{", i)) {
                    val m = envEndTagRegex.matchAt(text, i)
                    if (m != null) {
                        val name = m.groupValues[1]
                        val endEnd = m.range.last + 1
                        val matchIdx = stack.indexOfLast { it.first == name }
                        if (matchIdx >= 0) {
                            val (envName, beginStart, bodyStart) = stack.removeAt(matchIdx)
                            if (envName in activeEnvNames && pos in bodyStart..i) {
                                best =
                                    ActiveMathEnv(
                                        envName = envName,
                                        beginStart = beginStart,
                                        bodyStart = bodyStart,
                                        bodyEnd = i,
                                        endEnd = endEnd,
                                    )
                                break
                            }
                        }
                        i = endEnd
                        continue
                    }
                }
            }
            i++
        }
        if (best != null) return best
        // Support unclosed `\begin{env} ...` while actively editing inside a math span
        for (idx in stack.lastIndex downTo 0) {
            val (envName, beginStart, bodyStart) = stack[idx]
            if (envName in activeEnvNames && pos in bodyStart..span.innerEnd) {
                return ActiveMathEnv(
                    envName = envName,
                    beginStart = beginStart,
                    bodyStart = bodyStart,
                    bodyEnd = span.innerEnd,
                    endEnd = span.innerEnd,
                )
            }
        }
        return null
    }

    private fun insertEnvSeparator(
        text: String,
        selection: TextRange,
        token: String,
    ): TextFieldValue {
        if (activeMathEnv(text, selection) == null) {
            return TextFieldValue(text, selection)
        }
        val start = selection.min.coerceIn(0, text.length)
        val end = selection.max.coerceIn(start, text.length)
        val leadSpace = if (start > 0 && text[start - 1] == ' ') "" else " "
        val trailSpace = if (end < text.length && text[end] == ' ') "" else " "
        val insertion = "$leadSpace$token$trailSpace"
        val updated = text.take(start) + insertion + text.substring(end)
        return TextFieldValue(updated, TextRange(start + leadSpace.length + token.length + trailSpace.length))
    }

    fun insertEnvCell(value: TextFieldValue): TextFieldValue = insertEnvCell(value.text, value.selection)

    fun insertEnvCell(
        text: String,
        selection: TextRange,
    ): TextFieldValue = insertEnvSeparator(text, selection, "&")

    fun insertEnvRow(value: TextFieldValue): TextFieldValue = insertEnvRow(value.text, value.selection)

    fun insertEnvRow(
        text: String,
        selection: TextRange,
    ): TextFieldValue = insertEnvSeparator(text, selection, "\\\\")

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

    private fun isWordContinuationCodePoint(cp: Int): Boolean {
        if (Character.isLetterOrDigit(cp) || cp == '\''.code || cp == '_'.code) return true
        return when (Character.getType(cp)) {
            Character.NON_SPACING_MARK.toInt(),
            Character.COMBINING_SPACING_MARK.toInt(),
            Character.ENCLOSING_MARK.toInt(),
            -> true

            else -> false
        }
    }

    fun deleteWordBackward(value: TextFieldValue): TextFieldValue {
        val text = value.text
        var start = value.selection.min.coerceIn(0, text.length)
        val end = value.selection.max.coerceIn(start, text.length)
        if (start != end) {
            return TextFieldValue(text.take(start) + text.substring(end), TextRange(start))
        }
        if (start == 0) return value
        val bi = BreakIterator.getCharacterInstance()
        bi.setText(text)
        if (!bi.isBoundary(start)) {
            start = graphemeFollowing(text, start)
        }
        if (isInsideMath(text, start)) {
            return backspace(TextFieldValue(text, TextRange(start)))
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
        val prevCp = Character.codePointBefore(text, pos)
        val deleteFrom =
            if (isWordContinuationCodePoint(prevCp)) {
                while (pos > stopBoundary) {
                    val cp = Character.codePointBefore(text, pos)
                    if (!isWordContinuationCodePoint(cp)) break
                    pos = (pos - Character.charCount(cp)).coerceAtLeast(stopBoundary)
                }
                pos
            } else {
                graphemePreceding(text, pos).coerceAtLeast(stopBoundary)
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
    private val maxDepth: Int = 40,
) {
    private val history = ArrayDeque<TextFieldValue>()
    private val redoHistory = ArrayDeque<TextFieldValue>()
    private var sizeState by mutableIntStateOf(0)
    private var redoSizeState by mutableIntStateOf(0)
    private var lastEditKind: UndoEditKind? = null
    private var lastEditTimestampMs: Long = 0L

    val canUndo: Boolean get() = sizeState > 0
    val canRedo: Boolean get() = redoSizeState > 0

    fun push(snapshot: TextFieldValue) {
        clearRedo()
        lastEditKind = null
        if (history.lastOrNull() == snapshot) return
        if (history.size >= maxDepth) history.removeFirst()
        history.addLast(snapshot)
        sizeState = history.size
    }

    fun pushEdit(
        snapshot: TextFieldValue,
        kind: UndoEditKind = UndoEditKind.EXTERNAL,
        timestampMs: Long = 0L,
    ) {
        clearRedo()
        val withinBurst =
            timestampMs == 0L ||
                lastEditTimestampMs == 0L ||
                (timestampMs - lastEditTimestampMs) <= 2_000L
        if (kind == UndoEditKind.TYPING &&
            lastEditKind == UndoEditKind.TYPING &&
            withinBurst &&
            history.isNotEmpty()
        ) {
            // Coalesce consecutive typing steps into a single word-level undo snapshot.
            lastEditTimestampMs = timestampMs
            return
        }
        lastEditKind = kind
        lastEditTimestampMs = timestampMs
        if (history.lastOrNull() == snapshot) return
        if (history.size >= maxDepth) history.removeFirst()
        history.addLast(snapshot)
        sizeState = history.size
    }

    fun applyShorthand(
        before: TextFieldValue,
        outcome: ShorthandOutcome,
        timestampMs: Long = 0L,
    ): TextFieldValue {
        when (outcome) {
            is ShorthandOutcome.Plain -> {
                if (outcome.result != before) {
                    val kind =
                        if (outcome.result.text.length - before.text.length == 1 &&
                            outcome.result.text.getOrNull(before.selection.min.coerceIn(0, before.text.length)) == ' '
                        ) {
                            UndoEditKind.WHITESPACE
                        } else {
                            UndoEditKind.TYPING
                        }
                    pushEdit(before, kind, timestampMs)
                }
            }

            is ShorthandOutcome.Expanded -> {
                pushEdit(before, UndoEditKind.TYPING, timestampMs)
                pushEdit(outcome.preExpansionLiteral, UndoEditKind.SHORTHAND, timestampMs)
            }
        }
        return outcome.result
    }

    fun peek(): TextFieldValue? = history.lastOrNull()

    fun peekRedo(): TextFieldValue? = redoHistory.lastOrNull()

    fun pop(): TextFieldValue? {
        if (history.isEmpty()) return null
        val popped = history.removeLast()
        sizeState = history.size
        lastEditKind = null
        return popped
    }

    fun undo(current: TextFieldValue): TextFieldValue? {
        val restored = pop() ?: return null
        if (redoHistory.lastOrNull() != current) {
            if (redoHistory.size >= maxDepth) redoHistory.removeFirst()
            redoHistory.addLast(current)
            redoSizeState = redoHistory.size
        }
        return restored
    }

    fun redo(current: TextFieldValue): TextFieldValue? {
        if (redoHistory.isEmpty()) return null
        val restored = redoHistory.removeLast()
        redoSizeState = redoHistory.size
        lastEditKind = null
        if (history.lastOrNull() != current) {
            if (history.size >= maxDepth) history.removeFirst()
            history.addLast(current)
            sizeState = history.size
        }
        return restored
    }

    fun pushRedo(current: TextFieldValue) {
        if (redoHistory.lastOrNull() == current) return
        if (redoHistory.size >= maxDepth) redoHistory.removeFirst()
        redoHistory.addLast(current)
        redoSizeState = redoHistory.size
    }

    private fun clearRedo() {
        if (redoHistory.isNotEmpty()) {
            redoHistory.clear()
            redoSizeState = 0
        }
    }

    fun clear() {
        history.clear()
        sizeState = 0
        lastEditKind = null
        lastEditTimestampMs = 0L
        clearRedo()
    }
}
