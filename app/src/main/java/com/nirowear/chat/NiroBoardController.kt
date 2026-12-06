package com.nirowear.chat

import com.nirowear.R
import com.nirowear.renderer.MathSpanScanner

internal sealed interface NiroBoardPage {
    data object Alphabet : NiroBoardPage

    data class Math(
        val category: MathCategory,
    ) : NiroBoardPage
}

internal data class NiroBoardPageState(
    val page: NiroBoardPage = NiroBoardPage.Alphabet,
    val lastMathCategory: MathCategory = MathCategory.KEYPAD,
    val manualOverrideInsideMath: Boolean? = null,
    val punctuationLayer: Boolean = false,
)

internal enum class ShiftMode {
    OFF,
    SUPPRESSED,
    ONCE,
    LOCKED,
}

internal data class AlphabetKey(
    val char: Char,
    val secondary: String? = null,
) {
    val id: String get() = char.toString()
}

internal data class PunctKey(
    val id: String,
    val label: String,
    val insert: String = label,
    val secondary: String? = null,
)

internal sealed interface NiroBoardEvent {
    data class ManualToMath(
        val text: String,
        val caret: Int,
    ) : NiroBoardEvent

    data class ManualToAlphabet(
        val text: String,
        val caret: Int,
    ) : NiroBoardEvent

    data object TogglePunctuation : NiroBoardEvent

    data class SelectCategory(
        val category: MathCategory,
    ) : NiroBoardEvent

    data class MathKeyInserted(
        val key: MathKey,
        val beforeText: String,
        val beforeCaret: Int,
        val afterText: String,
        val afterCaret: Int,
    ) : NiroBoardEvent

    data class AlphabetTextInserted(
        val inserted: String,
        val beforeText: String,
        val beforeCaret: Int,
        val afterText: String,
        val afterCaret: Int,
    ) : NiroBoardEvent

    data class SlotJumped(
        val beforeText: String,
        val beforeCaret: Int,
        val afterText: String,
        val afterCaret: Int,
    ) : NiroBoardEvent

    data class CaretMoved(
        val text: String,
        val caret: Int,
    ) : NiroBoardEvent

    data class DelimToggled(
        val text: String,
        val caret: Int,
    ) : NiroBoardEvent

    data class Deleted(
        val beforeText: String,
        val beforeCaret: Int,
        val afterText: String,
        val afterCaret: Int,
    ) : NiroBoardEvent
}

internal object NiroBoardController {
    val qwertyRow1: List<AlphabetKey> =
        listOf(
            AlphabetKey('q', "1"),
            AlphabetKey('w', "2"),
            AlphabetKey('e', "3"),
            AlphabetKey('r', "4"),
            AlphabetKey('t', "5"),
            AlphabetKey('y', "6"),
            AlphabetKey('u', "7"),
            AlphabetKey('i', "8"),
            AlphabetKey('o', "9"),
            AlphabetKey('p', "0"),
        )

    val qwertyRow2: List<AlphabetKey> =
        listOf(
            AlphabetKey('a', "@"),
            AlphabetKey('s', "#"),
            AlphabetKey('d', "$"),
            AlphabetKey('f', "%"),
            AlphabetKey('g', "&"),
            AlphabetKey('h', "-"),
            AlphabetKey('j', "+"),
            AlphabetKey('k', "("),
            AlphabetKey('l', ")"),
        )

    val qwertyRow3: List<AlphabetKey> =
        listOf(
            AlphabetKey('z', "!"),
            AlphabetKey('x', "'"),
            AlphabetKey('c', ":"),
            AlphabetKey('v', ";"),
            AlphabetKey('b', ","),
            AlphabetKey('n', "."),
            AlphabetKey('m', "?"),
        )

    val punctRow1: List<PunctKey> =
        listOf(
            PunctKey("p_1", "1"),
            PunctKey("p_2", "2"),
            PunctKey("p_3", "3"),
            PunctKey("p_4", "4"),
            PunctKey("p_5", "5"),
            PunctKey("p_6", "6"),
            PunctKey("p_7", "7"),
            PunctKey("p_8", "8"),
            PunctKey("p_9", "9"),
            PunctKey("p_0", "0"),
        )

    val punctRow2: List<PunctKey> =
        listOf(
            PunctKey("p_dot", ".", secondary = "…"),
            PunctKey("p_comma", ",", secondary = ";"),
            PunctKey("p_qmark", "?"),
            PunctKey("p_bang", "!", secondary = "~"),
            PunctKey("p_apos", "'", secondary = "\""),
            PunctKey("p_minus", "-", secondary = "_"),
            PunctKey("p_plus", "+", secondary = "±"),
            PunctKey("p_star", "*", secondary = "^"),
            PunctKey("p_slash", "/", secondary = "\\"),
        )

    val punctRow3: List<PunctKey> =
        listOf(
            PunctKey("p_lparen", "(", secondary = "["),
            PunctKey("p_rparen", ")", secondary = "]"),
            PunctKey("p_colon", ":", secondary = "{"),
            PunctKey("p_semi", ";", secondary = "}"),
            PunctKey("p_pipe", "|", secondary = "~"),
            PunctKey("p_at", "@", secondary = "#"),
            PunctKey("p_eq", "=", secondary = "≠"),
        )

    val mathSecondaryByChar: Map<Char, MathKey> =
        linkedMapOf(
            'a' to MathKey("^", "^{}", R.string.chat_math_key_sup, id = "alpha_math_sup"),
            's' to MathKey("_", "_{}", R.string.chat_math_key_sub, id = "alpha_math_sub"),
            'd' to MathKey("*", "*", R.string.chat_math_key_star, isRaw = true, id = "alpha_math_star"),
            'f' to MathKey("/", "/", R.string.chat_math_key_slash, isRaw = true, id = "alpha_math_slash"),
            'g' to MathKey("|", "|", R.string.chat_math_key_pipe, isRaw = true, id = "alpha_math_pipe"),
            'z' to MathKey("=", "=", R.string.chat_math_key_equals, isRaw = true, id = "alpha_math_eq"),
            'x' to MathKey("→", "\\to", R.string.chat_math_key_to, id = "alpha_math_to"),
            'c' to MathKey("{", "\\{", R.string.chat_math_key_lbrace, unicodeInsert = "{", id = "alpha_math_lbrace"),
            'v' to MathKey("}", "\\}", R.string.chat_math_key_rbrace, unicodeInsert = "}", id = "alpha_math_rbrace"),
            'n' to MathKey("∈", "\\in", R.string.chat_math_key_in, id = "alpha_math_in"),
            'm' to
                MathKey(
                    "ε",
                    "\\varepsilon",
                    R.string.chat_math_key_varepsilon,
                    unicodeInsert = "ε",
                    id = "alpha_math_varepsilon",
                ),
        )

    fun mathSecondaryFor(ch: Char): MathKey? = mathSecondaryByChar[ch]

    fun reducePage(
        state: NiroBoardPageState,
        event: NiroBoardEvent,
    ): NiroBoardPageState {
        val next =
            when (event) {
                is NiroBoardEvent.ManualToMath -> {
                    val inside = MathSpanScanner.isInsideMath(event.text, event.caret, editingMode = true)
                    state.copy(
                        page = NiroBoardPage.Math(state.lastMathCategory),
                        manualOverrideInsideMath = if (!inside) false else null,
                        punctuationLayer = false,
                    )
                }

                is NiroBoardEvent.ManualToAlphabet -> {
                    val inside = MathSpanScanner.isInsideMath(event.text, event.caret, editingMode = true)
                    state.copy(
                        page = NiroBoardPage.Alphabet,
                        manualOverrideInsideMath = if (inside) true else null,
                        punctuationLayer = false,
                    )
                }

                NiroBoardEvent.TogglePunctuation -> {
                    if (state.page is NiroBoardPage.Alphabet) {
                        state.copy(punctuationLayer = !state.punctuationLayer)
                    } else {
                        state.copy(page = NiroBoardPage.Alphabet, punctuationLayer = true)
                    }
                }

                is NiroBoardEvent.SelectCategory -> {
                    state.copy(
                        page = NiroBoardPage.Math(event.category),
                        lastMathCategory = event.category,
                    )
                }

                is NiroBoardEvent.MathKeyInserted -> {
                    val afterInside =
                        MathSpanScanner.isInsideMath(
                            event.afterText,
                            event.afterCaret,
                            editingMode = true,
                        )
                    // Opening a template from Structures flows directly to Keypad so slots fill without extra hops.
                    if (event.key.forceMathWrap && afterInside) {
                        val targetCategory =
                            if (state.page == NiroBoardPage.Math(MathCategory.STRUCTURES)) {
                                MathCategory.KEYPAD
                            } else {
                                state.lastMathCategory
                            }
                        state.copy(
                            page = NiroBoardPage.Math(targetCategory),
                            lastMathCategory = targetCategory,
                            manualOverrideInsideMath = null,
                        )
                    } else {
                        val effective = clearStaleOverride(state, afterInside)
                        if (effective.manualOverrideInsideMath != null) {
                            effective
                        } else if (afterInside) {
                            effective.copy(page = NiroBoardPage.Math(effective.lastMathCategory))
                        } else {
                            // Rule 3: chaining keys inside Math stays on Math, or follows context.
                            effective
                        }
                    }
                }

                is NiroBoardEvent.AlphabetTextInserted -> {
                    val afterInside =
                        MathSpanScanner.isInsideMath(
                            event.afterText,
                            event.afterCaret,
                            editingMode = true,
                        )
                    val effective = clearStaleOverride(state, afterInside)
                    if (effective.manualOverrideInsideMath != null) {
                        effective
                    } else if (!afterInside) {
                        effective.copy(page = NiroBoardPage.Alphabet)
                    } else {
                        effective
                    }
                }

                is NiroBoardEvent.SlotJumped -> {
                    val beforeInside =
                        MathSpanScanner.isInsideMath(event.beforeText, event.beforeCaret, editingMode = true)
                    val afterInside =
                        MathSpanScanner.isInsideMath(event.afterText, event.afterCaret, editingMode = true)
                    val effective = clearStaleOverride(state, afterInside)
                    when {
                        effective.manualOverrideInsideMath != null -> effective
                        beforeInside && !afterInside -> effective.copy(page = NiroBoardPage.Alphabet)
                        afterInside -> effective.copy(page = NiroBoardPage.Math(effective.lastMathCategory))
                        else -> effective
                    }
                }

                is NiroBoardEvent.CaretMoved -> {
                    val inside = MathSpanScanner.isInsideMath(event.text, event.caret, editingMode = true)
                    val effective = clearStaleOverride(state, inside)
                    if (effective.manualOverrideInsideMath != null) {
                        effective
                    } else if (inside) {
                        effective.copy(page = NiroBoardPage.Math(effective.lastMathCategory))
                    } else {
                        effective.copy(page = NiroBoardPage.Alphabet)
                    }
                }

                is NiroBoardEvent.DelimToggled -> {
                    val inside = MathSpanScanner.isInsideMath(event.text, event.caret, editingMode = true)
                    state.copy(
                        page = if (inside) NiroBoardPage.Math(state.lastMathCategory) else NiroBoardPage.Alphabet,
                        manualOverrideInsideMath = null,
                    )
                }

                is NiroBoardEvent.Deleted -> {
                    val beforeInside =
                        MathSpanScanner.isInsideMath(event.beforeText, event.beforeCaret, editingMode = true)
                    val afterInside =
                        MathSpanScanner.isInsideMath(event.afterText, event.afterCaret, editingMode = true)
                    val effective = clearStaleOverride(state, afterInside)
                    when {
                        effective.manualOverrideInsideMath != null -> {
                            effective
                        }

                        beforeInside && !afterInside -> {
                            effective.copy(page = NiroBoardPage.Alphabet)
                        }

                        !beforeInside && afterInside -> {
                            effective.copy(page = NiroBoardPage.Math(effective.lastMathCategory))
                        }

                        else -> {
                            effective
                        }
                    }
                }
            }
        return if (next.page is NiroBoardPage.Math && next.punctuationLayer) {
            next.copy(punctuationLayer = false)
        } else {
            next
        }
    }

    private fun clearStaleOverride(
        state: NiroBoardPageState,
        currentInsideMath: Boolean,
    ): NiroBoardPageState {
        val overrideInside = state.manualOverrideInsideMath ?: return state
        return if (currentInsideMath != overrideInside) {
            state.copy(manualOverrideInsideMath = null)
        } else {
            state
        }
    }

    fun shouldAutoCapitalize(
        text: String,
        caret: Int,
    ): Boolean {
        val pos = caret.coerceIn(0, text.length)
        if (MathSpanScanner.isInsideMath(text, pos, editingMode = true)) return false
        if (pos == 0) return true
        var i = pos - 1
        while (i >= 0 && text[i] == ' ') i--
        if (i < 0) return true
        val hadSpaceAfterPunct = i < pos - 1
        return hadSpaceAfterPunct && (text[i] == '.' || text[i] == '?' || text[i] == '!')
    }

    fun effectiveShiftForDisplay(
        shiftMode: ShiftMode,
        text: String,
        caret: Int,
    ): ShiftMode =
        when (shiftMode) {
            ShiftMode.OFF -> if (shouldAutoCapitalize(text, caret)) ShiftMode.ONCE else ShiftMode.OFF
            ShiftMode.SUPPRESSED -> ShiftMode.OFF
            ShiftMode.ONCE -> ShiftMode.ONCE
            ShiftMode.LOCKED -> ShiftMode.LOCKED
        }

    fun toggleShift(
        explicitShift: ShiftMode,
        effectiveShift: ShiftMode,
        lock: Boolean,
    ): ShiftMode =
        if (lock) {
            if (explicitShift == ShiftMode.LOCKED) ShiftMode.OFF else ShiftMode.LOCKED
        } else {
            when {
                explicitShift == ShiftMode.LOCKED -> ShiftMode.OFF
                effectiveShift != ShiftMode.OFF -> ShiftMode.SUPPRESSED
                else -> ShiftMode.ONCE
            }
        }

    fun applyShift(
        letter: Char,
        effectiveShift: ShiftMode,
    ): Char =
        if (effectiveShift == ShiftMode.OFF || effectiveShift == ShiftMode.SUPPRESSED) {
            letter.lowercaseChar()
        } else {
            letter.uppercaseChar()
        }

    fun nextShiftAfterLetter(explicitShift: ShiftMode): ShiftMode =
        if (explicitShift == ShiftMode.LOCKED) ShiftMode.LOCKED else ShiftMode.OFF

    fun nextShiftAfterEdit(explicitShift: ShiftMode): ShiftMode =
        if (explicitShift == ShiftMode.SUPPRESSED) ShiftMode.OFF else explicitShift
}
