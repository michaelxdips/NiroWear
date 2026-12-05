package com.nirowear.chat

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

internal sealed interface NiroBoardEvent {
    data class ManualToMath(
        val text: String,
        val caret: Int,
    ) : NiroBoardEvent

    data class ManualToAlphabet(
        val text: String,
        val caret: Int,
    ) : NiroBoardEvent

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
            AlphabetKey('z', "="),
            AlphabetKey('x', "/"),
            AlphabetKey('c', ":"),
            AlphabetKey('v', ";"),
            AlphabetKey('b', ","),
            AlphabetKey('n', "."),
            AlphabetKey('m', "?"),
        )

    fun reducePage(
        state: NiroBoardPageState,
        event: NiroBoardEvent,
    ): NiroBoardPageState =
        when (event) {
            is NiroBoardEvent.ManualToMath -> {
                val inside = MathSpanScanner.isInsideMath(event.text, event.caret, editingMode = true)
                state.copy(
                    page = NiroBoardPage.Math(state.lastMathCategory),
                    manualOverrideInsideMath = if (!inside) false else null,
                )
            }

            is NiroBoardEvent.ManualToAlphabet -> {
                val inside = MathSpanScanner.isInsideMath(event.text, event.caret, editingMode = true)
                state.copy(
                    page = NiroBoardPage.Alphabet,
                    manualOverrideInsideMath = if (inside) true else null,
                )
            }

            is NiroBoardEvent.SelectCategory -> {
                state.copy(
                    page = NiroBoardPage.Math(event.category),
                    lastMathCategory = event.category,
                )
            }

            is NiroBoardEvent.MathKeyInserted -> {
                val afterInside = MathSpanScanner.isInsideMath(event.afterText, event.afterCaret, editingMode = true)
                // Starting a forceMathWrap template always enters Math mode cleanly.
                if (event.key.forceMathWrap && afterInside) {
                    state.copy(
                        page = NiroBoardPage.Math(state.lastMathCategory),
                        manualOverrideInsideMath = null,
                    )
                } else {
                    val effective = clearStaleOverride(state, afterInside)
                    val bracketClosed =
                        isOutermostClosingBracket(
                            event.key.insert,
                            event.beforeText,
                            event.beforeCaret,
                            event.afterText,
                            event.afterCaret,
                        )
                    if (effective.manualOverrideInsideMath != null) {
                        effective
                    } else if (bracketClosed) {
                        effective.copy(page = NiroBoardPage.Alphabet)
                    } else if (afterInside) {
                        effective.copy(page = NiroBoardPage.Math(effective.lastMathCategory))
                    } else {
                        // Rule 3: chaining keys inside Math stays on Math when manually opened, or follows context.
                        effective
                    }
                }
            }

            is NiroBoardEvent.AlphabetTextInserted -> {
                val afterInside = MathSpanScanner.isInsideMath(event.afterText, event.afterCaret, editingMode = true)
                val effective = clearStaleOverride(state, afterInside)
                val bracketClosed =
                    isOutermostClosingBracket(
                        event.inserted,
                        event.beforeText,
                        event.beforeCaret,
                        event.afterText,
                        event.afterCaret,
                    )
                if (effective.manualOverrideInsideMath != null) {
                    effective
                } else if (!afterInside) {
                    effective.copy(page = NiroBoardPage.Alphabet)
                } else if (bracketClosed) {
                    effective.copy(page = NiroBoardPage.Alphabet)
                } else {
                    effective
                }
            }

            is NiroBoardEvent.SlotJumped -> {
                val beforeInside = MathSpanScanner.isInsideMath(event.beforeText, event.beforeCaret, editingMode = true)
                val afterInside = MathSpanScanner.isInsideMath(event.afterText, event.afterCaret, editingMode = true)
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
                val beforeInside = MathSpanScanner.isInsideMath(event.beforeText, event.beforeCaret, editingMode = true)
                val afterInside = MathSpanScanner.isInsideMath(event.afterText, event.afterCaret, editingMode = true)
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

    /**
     * Rule 2: Returns true when inserting a closing `)`, `]`, or `}` inside a math span brings
     * the unclosed open-bracket depth (`(`, `[`, `\{`) from `>= 1` down to `0` (or exits math),
     * while returning false if an outer bracket remains open.
     */
    private fun isOutermostClosingBracket(
        inserted: String,
        beforeText: String,
        beforeCaret: Int,
        afterText: String,
        afterCaret: Int,
    ): Boolean {
        if (inserted != ")" && inserted != "]" && inserted != "}" && inserted != "\\}") return false
        val spanBefore = MathSpanScanner.findActiveSpan(beforeText, beforeCaret, editingMode = true) ?: return false
        val spanAfter = MathSpanScanner.findActiveSpan(afterText, afterCaret, editingMode = true) ?: return true
        val depthBefore =
            openBracketDepth(
                beforeText,
                spanBefore.innerStart,
                beforeCaret.coerceIn(spanBefore.innerStart, spanBefore.innerEnd),
            )
        val depthAfter =
            openBracketDepth(
                afterText,
                spanAfter.innerStart,
                afterCaret.coerceIn(spanAfter.innerStart, spanAfter.innerEnd),
            )
        return depthBefore > 0 && depthAfter == 0
    }

    private fun openBracketDepth(
        text: String,
        from: Int,
        to: Int,
    ): Int {
        var depth = 0
        var i = from
        while (i < to && i < text.length) {
            val ch = text[i]
            if (ch == '\\' && i + 1 < to) {
                val next = text[i + 1]
                if (next == '{' || next == '(' || next == '[') {
                    depth++
                    i += 2
                    continue
                }
                if (next == '}' || next == ')' || next == ']') {
                    if (depth > 0) depth--
                    i += 2
                    continue
                }
                i += 2
                continue
            }
            when (ch) {
                '(', '[', '{' -> depth++
                ')', ']', '}' -> if (depth > 0) depth--
            }
            i++
        }
        return depth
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
