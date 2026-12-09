package com.example.aimentor.utils

import android.graphics.Color
import android.graphics.Typeface
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.SubscriptSpan
import android.text.style.SuperscriptSpan
import android.text.style.TypefaceSpan

/**
 * Formats mathematical formulas (LaTeX, exponents like x^2, subscripts like x_1, fractions, roots,
 * Greek symbols) and Markdown (bold, italic, inline code, bullets) into clean native Android
 * typography so AI explanations render smoothly without broken raw markup characters.
 */
object MathTextFormatter {

    private const val MARKER_START = '\u0001'
    private const val MARKER_END = '\u0002'

    private val SUPERSCRIPT_MAP = mapOf(
        '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
        '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
        '+' to '⁺', '-' to '⁻', '=' to '⁼', '(' to '⁽', ')' to '⁾',
        'a' to 'ᵃ', 'b' to 'ᵇ', 'c' to 'ᶜ', 'd' to 'ᵈ', 'e' to 'ᵉ',
        'f' to 'ᶠ', 'g' to 'ᵍ', 'h' to 'ʰ', 'i' to 'ⁱ', 'j' to 'ʲ',
        'k' to 'ᵏ', 'l' to 'ˡ', 'm' to 'ᵐ', 'n' to 'ⁿ', 'o' to 'ᵒ',
        'p' to 'ᵖ', 'r' to 'ʳ', 's' to 'ˢ', 't' to 'ᵗ', 'u' to 'ᵘ',
        'v' to 'ᵛ', 'w' to 'ʷ', 'x' to 'ˣ', 'y' to 'ʸ', 'z' to 'ᶻ'
    )

    private val SUBSCRIPT_MAP = mapOf(
        '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
        '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
        '+' to '₊', '-' to '₋', '=' to '₌', '(' to '₍', ')' to '₎',
        'a' to 'ₐ', 'e' to 'ₑ', 'h' to 'ₕ', 'i' to 'ᵢ', 'j' to 'ⱼ',
        'k' to 'ₖ', 'l' to 'ₗ', 'm' to 'ₘ', 'n' to 'ₙ', 'o' to 'ₒ',
        'p' to 'ₚ', 'r' to 'ᵣ', 's' to 'ₛ', 't' to 'ₜ', 'u' to 'ᵤ',
        'v' to 'ᵥ', 'x' to 'ₓ'
    )

    private val LATEX_COMMANDS = mapOf(
        // Greek uppercase & lowercase
        "Delta" to "Δ", "delta" to "δ",
        "Alpha" to "Α", "alpha" to "α",
        "Beta" to "Β", "beta" to "β",
        "Gamma" to "Γ", "gamma" to "γ",
        "Theta" to "Θ", "theta" to "θ",
        "Lambda" to "Λ", "lambda" to "λ",
        "Mu" to "Μ", "mu" to "μ",
        "Pi" to "Π", "pi" to "π",
        "Sigma" to "Σ", "sigma" to "σ",
        "Phi" to "Φ", "phi" to "φ", "varphi" to "φ",
        "Omega" to "Ω", "omega" to "ω",
        "epsilon" to "ε", "varepsilon" to "ε",
        "rho" to "ρ", "tau" to "τ", "nu" to "ν",
        // Operators & relations
        "pm" to "±", "mp" to "∓",
        "times" to "×", "div" to "÷", "cdot" to "·", "ast" to "*",
        "neq" to "≠", "ne" to "≠",
        "leq" to "≤", "le" to "≤", "leqslant" to "≤",
        "geq" to "≥", "ge" to "≥", "geqslant" to "≥",
        "approx" to "≈", "equiv" to "≡", "sim" to "~", "propto" to "∝",
        "infty" to "∞", "partial" to "∂", "nabla" to "∇",
        "sum" to "∑", "prod" to "∏", "int" to "∫",
        "forall" to "∀", "exists" to "∃",
        "in" to "∈", "notin" to "∉",
        "subset" to "⊂", "subseteq" to "⊆", "supset" to "⊃", "supseteq" to "⊇",
        "cup" to "∪", "cap" to "∩", "emptyset" to "∅", "varnothing" to "∅",
        "angle" to "∠", "perp" to "⊥", "parallel" to "∥", "triangle" to "△",
        "circ" to "°", "degree" to "°",
        // Arrows
        "Rightarrow" to "⇒", "implies" to "⇒",
        "Leftarrow" to "⇐",
        "Leftrightarrow" to "⇔", "iff" to "⇔",
        "rightarrow" to "→", "to" to "→",
        "leftarrow" to "←",
        "leftrightarrow" to "↔",
        // Sizing modifiers (strip cleanly)
        "left" to "", "right" to "",
        "big" to "", "Big" to "", "bigl" to "", "bigr" to "",
        "quad" to "  ", "qquad" to "    ",
        "ldots" to "...", "cdots" to "⋯", "dots" to "...",
        // Standard trig/log function names
        "sin" to "sin", "cos" to "cos", "tan" to "tan", "cot" to "cot",
        "sec" to "sec", "csc" to "csc", "ln" to "ln", "log" to "log",
        "lim" to "lim", "max" to "max", "min" to "min"
    )

    private val LATEX_ESCAPE_PREFIXES_N = listOf(
        "neq", "nabla", "notin", "nu", "neg", "natural", "nless", "ngtr"
    )
    private val LATEX_ESCAPE_PREFIXES_R = listOf(
        "rightarrow", "Rightarrow", "right", "rho", "rangle", "rceil", "rfloor"
    )
    private val LATEX_ESCAPE_PREFIXES_T = listOf(
        "times", "theta", "text", "textbf", "textit", "textrm", "tfrac", "to", "tan", "tau", "triangle", "top"
    )

    /**
     * Prevents org.json.JSONObject from corrupting LaTeX commands inside JSON strings
     * (such as turning \frac into FormFeed + rac, \times into Tab + imes, or \neq into Newline + eq,
     * or throwing JSONException on \Delta / \sqrt / \pm).
     */
    fun sanitizeJsonLatexEscapes(rawJson: String): String {
        if (!rawJson.contains('\\')) return rawJson
        val sb = StringBuilder(rawJson.length + 32)
        var i = 0
        val n = rawJson.length
        while (i < n) {
            val ch = rawJson[i]
            if (ch != '\\' || i + 1 >= n) {
                sb.append(ch)
                i++
                continue
            }

            val next = rawJson[i + 1]
            when (next) {
                '\\', '"', '/' -> {
                    sb.append('\\').append(next)
                    i += 2
                }
                'u' -> {
                    if (i + 5 < n && rawJson.substring(i + 2, i + 6).all {
                            it.isDigit() || it.lowercaseChar() in 'a'..'f'
                        }
                    ) {
                        sb.append(rawJson, i, i + 6)
                        i += 6
                    } else {
                        sb.append("\\\\")
                        i++
                    }
                }
                'f', 'b' -> {
                    // \frac, \forall, \beta, \binom, \bar... (FormFeed/Backspace never belong in prose JSON)
                    if (i + 2 < n && rawJson[i + 2].isLetter()) {
                        sb.append("\\\\")
                        i++
                    } else {
                        sb.append('\\').append(next)
                        i += 2
                    }
                }
                'n' -> {
                    val rest = rawJson.substring(i + 1)
                    val isLatexN = LATEX_ESCAPE_PREFIXES_N.any { prefix ->
                        rest.startsWith(prefix) && (rest.length == prefix.length || !rest[prefix.length].isLetter())
                    } || (rest.startsWith("ne") && rest.length > 2 && !rest[2].isLetter())
                    if (isLatexN) {
                        sb.append("\\\\")
                        i++
                    } else {
                        sb.append("\\n")
                        i += 2
                    }
                }
                'r' -> {
                    val rest = rawJson.substring(i + 1)
                    val isLatexR = LATEX_ESCAPE_PREFIXES_R.any { prefix ->
                        rest.startsWith(prefix) && (rest.length == prefix.length || !rest[prefix.length].isLetter())
                    }
                    if (isLatexR) {
                        sb.append("\\\\")
                        i++
                    } else {
                        sb.append("\\r")
                        i += 2
                    }
                }
                't' -> {
                    val rest = rawJson.substring(i + 1)
                    val isLatexT = LATEX_ESCAPE_PREFIXES_T.any { prefix ->
                        rest.startsWith(prefix) && (rest.length == prefix.length || !rest[prefix.length].isLetter())
                    }
                    if (isLatexT) {
                        sb.append("\\\\")
                        i++
                    } else {
                        sb.append("\\t")
                        i += 2
                    }
                }
                else -> {
                    // Unescaped LaTeX command like \Delta, \sqrt, \pm, \cdot, \(, \)
                    sb.append("\\\\")
                    i++
                }
            }
        }
        return sb.toString()
    }

    /**
     * Pure-Kotlin converter turning LaTeX & ASCII math into clean Unicode math strings
     * (safe for JVM unit tests and plain String contexts like chips).
     */
    fun toCleanMathString(raw: String, preserveSpanMarkers: Boolean = false): String {
        if (raw.isBlank()) return raw

        // 0. Heal control characters if an older cached SQLite entry had \frac / \beta / \times eaten by JSON
        var s = raw
            .replace("\u000Crac{", "\\frac{")
            .replace("\u000Cforall", "\\forall")
            .replace("\u0008eta", "\\beta")
            .replace("\t" + "imes", "\\times")
            .replace("\t" + "heta", "\\theta")
            .replace("\t" + "ext{", "\\text{")
            .replace("\r\n", "\n")

        // 1. Protect inline backtick code spans (`...`) so code operators like `a ^ 2` or `user_id` stay untouched
        val codeBlocks = mutableListOf<String>()
        s = Regex("""`([^`\n]+)`""").replace(s) { m ->
            val idx = codeBlocks.size
            codeBlocks.add(m.groupValues[1])
            "${MARKER_START}CODE:$idx${MARKER_END}"
        }

        // 2. Strip LaTeX display & inline math delimiters: $$...$$, \[...\], \(...\), and $...$
        s = Regex("""\$\$([\s\S]*?)\$\$""").replace(s) { m ->
            val inner = m.groupValues[1].trim()
            if (inner.contains('\n')) "\n$inner\n" else " $inner "
        }
        s = Regex("""\\\[([\s\S]*?)\\\]""").replace(s) { m ->
            val inner = m.groupValues[1].trim()
            if (inner.contains('\n')) "\n$inner\n" else " $inner "
        }
        s = Regex("""\\\(([\s\S]*?)\\\)""").replace(s) { m -> m.groupValues[1].trim() }
        // Matched $...$ on the same line (avoiding currency like "$10 and $20" by disallowing space right after opening $)
        s = Regex("""\$(?!\s)([^\$\n]+?)(?<!\s)\$""").replace(s) { m -> m.groupValues[1] }

        // 3. Convert \mathbb{R} -> ℝ, etc., and unwrap \text{...}, \mathbf{...}
        s = replaceBlackboardBold(s)
        s = unwrapStyledCommands(s)

        // 4. Replace LaTeX Spacing (\, \; \!) and standard symbol commands (\Delta, \pm, \cdot...)
        s = s.replace("\\,", " ").replace("\\;", " ").replace("\\!", "")
            .replace("\\%", "%").replace("\\{", "{").replace("\\}", "}")

        s = Regex("""\\([a-zA-Z]+)""").replace(s) { m ->
            val cmd = m.groupValues[1]
            // Keep structural commands (\frac, \dfrac, \tfrac, \sqrt) for step 5
            if (cmd == "frac" || cmd == "dfrac" || cmd == "tfrac" || cmd == "sqrt") {
                m.value
            } else {
                LATEX_COMMANDS[cmd] ?: cmd
            }
        }

        // 5. Resolve \sqrt[n]{...} and \sqrt{...}, then \frac{num}{den}
        s = resolveSquareRoots(s)
        s = resolveFractions(s)

        // 6. Clean common ASCII math shorthands outside words (e.g. >=, <=, !=, ->, =>, ^\circ)
        s = s.replace("^°", "°")
            .replace(">=", "≥")
            .replace("<=", "≤")
            .replace("!=", "≠")
            .replace("<=>", "⇔")
            .replace("=>", "⇒")
            .replace("->", "→")

        // 7. Resolve Exponents (^{...}, ^(...), ^2) and Subscripts (_{...}, _(...), x_1, H_2O)
        s = resolveExponents(s, preserveSpanMarkers)
        s = resolveSubscripts(s, preserveSpanMarkers)

        // 8. Tidy excessive horizontal spaces created around inline math blocks while keeping indentation
        s = s.lines().joinToString("\n") { line ->
            val leading = line.takeWhile { it == ' ' }
            val body = line.drop(leading.length).replace(Regex(""" {2,}"""), " ").trimEnd()
            leading + body
        }.replace(Regex("""\n{3,}"""), "\n\n").trim()

        // 9. Restore inline code blocks
        if (!preserveSpanMarkers) {
            codeBlocks.forEachIndexed { idx, code ->
                s = s.replace("${MARKER_START}CODE:$idx${MARKER_END}", "`$code`")
            }
        } else {
            codeBlocks.forEachIndexed { idx, code ->
                s = s.replace("${MARKER_START}CODE:$idx${MARKER_END}", "${MARKER_START}RAWCODE:$code${MARKER_END}")
            }
        }

        return s
    }

    /**
     * Produces an Android Spannable CharSequence rendering Markdown (**bold**, *italic*, `code`,
     * ### headings, bullet lists) alongside Unicode & Spannable superscripts/subscripts.
     */
    fun formatRich(raw: String): CharSequence {
        if (raw.isBlank()) return raw
        var cleaned = toCleanMathString(raw, preserveSpanMarkers = true)

        // Normalize Markdown bullets & headings at line starts
        cleaned = cleaned.lines().joinToString("\n") { line ->
            val trimmed = line.trimStart()
            val indent = line.take(line.length - trimmed.length)
            when {
                trimmed.startsWith("### ") -> "$indent**${trimmed.removePrefix("### ").trim()}**"
                trimmed.startsWith("## ") -> "$indent**${trimmed.removePrefix("## ").trim()}**"
                trimmed.startsWith("# ") -> "$indent**${trimmed.removePrefix("# ").trim()}**"
                trimmed.startsWith("* ") -> "$indent• ${trimmed.removePrefix("* ")}"
                trimmed.startsWith("- ") -> "$indent• ${trimmed.removePrefix("- ")}"
                else -> line
            }
        }

        val builder = SpannableStringBuilder()
        var i = 0
        val n = cleaned.length

        while (i < n) {
            // 1. Check internal markers: SUP / SUB / RAWCODE
            if (cleaned[i] == MARKER_START) {
                val endIdx = cleaned.indexOf(MARKER_END, i + 1)
                if (endIdx != -1) {
                    val payload = cleaned.substring(i + 1, endIdx)
                    when {
                        payload.startsWith("SUP:") -> {
                            val content = payload.removePrefix("SUP:")
                            val start = builder.length
                            builder.append(content)
                            val end = builder.length
                            if (end > start) {
                                builder.setSpan(SuperscriptSpan(), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                                builder.setSpan(RelativeSizeSpan(0.75f), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                            }
                        }
                        payload.startsWith("SUB:") -> {
                            val content = payload.removePrefix("SUB:")
                            val start = builder.length
                            builder.append(content)
                            val end = builder.length
                            if (end > start) {
                                builder.setSpan(SubscriptSpan(), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                                builder.setSpan(RelativeSizeSpan(0.75f), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                            }
                        }
                        payload.startsWith("RAWCODE:") -> {
                            val content = payload.removePrefix("RAWCODE:")
                            val start = builder.length
                            builder.append("\u00A0").append(content).append("\u00A0")
                            val end = builder.length
                            builder.setSpan(TypefaceSpan("monospace"), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                            builder.setSpan(BackgroundColorSpan(Color.parseColor("#F1F5F9")), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                            builder.setSpan(ForegroundColorSpan(Color.parseColor("#1E40AF")), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                            builder.setSpan(RelativeSizeSpan(0.93f), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                        else -> builder.append(payload)
                    }
                    i = endIdx + 1
                    continue
                }
            }

            // 2. Check Markdown **bold**
            if (i + 1 < n && cleaned[i] == '*' && cleaned[i + 1] == '*') {
                val closeBold = cleaned.indexOf("**", i + 2)
                if (closeBold != -1 && closeBold > i + 2) {
                    val boldInner = cleaned.substring(i + 2, closeBold)
                    val start = builder.length
                    builder.append(formatRichFragmentWithoutOuterBold(boldInner))
                    val end = builder.length
                    if (end > start) {
                        builder.setSpan(StyleSpan(Typeface.BOLD), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    i = closeBold + 2
                    continue
                }
            }

            builder.append(cleaned[i])
            i++
        }

        return builder
    }

    private fun formatRichFragmentWithoutOuterBold(segment: String): CharSequence {
        if (!segment.contains(MARKER_START)) return segment
        val subBuilder = SpannableStringBuilder()
        var i = 0
        while (i < segment.length) {
            if (segment[i] == MARKER_START) {
                val endIdx = segment.indexOf(MARKER_END, i + 1)
                if (endIdx != -1) {
                    val payload = segment.substring(i + 1, endIdx)
                    val start = subBuilder.length
                    when {
                        payload.startsWith("SUP:") -> {
                            subBuilder.append(payload.removePrefix("SUP:"))
                            subBuilder.setSpan(SuperscriptSpan(), start, subBuilder.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                            subBuilder.setSpan(RelativeSizeSpan(0.75f), start, subBuilder.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                        payload.startsWith("SUB:") -> {
                            subBuilder.append(payload.removePrefix("SUB:"))
                            subBuilder.setSpan(SubscriptSpan(), start, subBuilder.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                            subBuilder.setSpan(RelativeSizeSpan(0.75f), start, subBuilder.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                        payload.startsWith("RAWCODE:") -> {
                            subBuilder.append(payload.removePrefix("RAWCODE:"))
                            subBuilder.setSpan(TypefaceSpan("monospace"), start, subBuilder.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                    }
                    i = endIdx + 1
                    continue
                }
            }
            subBuilder.append(segment[i])
            i++
        }
        return subBuilder
    }

    private fun extractBracedGroup(text: String, openBraceIdx: Int): Pair<String, Int>? {
        if (openBraceIdx !in text.indices || text[openBraceIdx] != '{') return null
        var depth = 0
        var idx = openBraceIdx
        while (idx < text.length) {
            when (text[idx]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) {
                        return Pair(text.substring(openBraceIdx + 1, idx), idx + 1)
                    }
                }
            }
            idx++
        }
        return null
    }

    private fun replaceBlackboardBold(input: String): String {
        val bbMap = mapOf("R" to "ℝ", "Z" to "ℤ", "N" to "ℕ", "Q" to "ℚ", "C" to "ℂ")
        return Regex("""\\mathbb\{([A-Z])\}""").replace(input) { m ->
            bbMap[m.groupValues[1]] ?: m.groupValues[1]
        }
    }

    private fun unwrapStyledCommands(input: String): String {
        var s = input
        val wrapperCmds = listOf("textbf", "mathbf", "text", "textrm", "textit", "mathrm", "mathcal", "overline", "underline", "hat", "bar", "vec")
        var passes = 0
        while (passes < 15) {
            var changed = false
            for (cmd in wrapperCmds) {
                val token = "\\$cmd{"
                val pos = s.indexOf(token)
                if (pos != -1) {
                    val braceIdx = pos + token.length - 1
                    val extracted = extractBracedGroup(s, braceIdx)
                    if (extracted != null) {
                        val (inner, nextIdx) = extracted
                        val replacement = when (cmd) {
                            "textbf", "mathbf" -> "**$inner**"
                            "vec" -> if (inner.length == 1) "$inner\u20D7" else inner
                            else -> inner
                        }
                        s = s.substring(0, pos) + replacement + s.substring(nextIdx)
                        changed = true
                    }
                }
            }
            if (!changed) break
            passes++
        }
        return s
    }

    private fun resolveSquareRoots(input: String): String {
        var s = input
        var passes = 0
        while (passes < 20) {
            val pos = s.indexOf("\\sqrt")
            if (pos == -1) break
            var cursor = pos + 5
            while (cursor < s.length && s[cursor] == ' ') cursor++

            var rootPrefix = "√"
            if (cursor < s.length && s[cursor] == '[') {
                val closeBracket = s.indexOf(']', cursor + 1)
                if (closeBracket != -1) {
                    val deg = s.substring(cursor + 1, closeBracket).trim()
                    rootPrefix = when (deg) {
                        "2", "" -> "√"
                        "3" -> "∛"
                        "4" -> "∜"
                        else -> "${toUnicodeSuperscriptOrFallback(deg, false)}√"
                    }
                    cursor = closeBracket + 1
                    while (cursor < s.length && s[cursor] == ' ') cursor++
                }
            }

            if (cursor < s.length && s[cursor] == '{') {
                val extracted = extractBracedGroup(s, cursor)
                if (extracted != null) {
                    val (innerRaw, nextIdx) = extracted
                    val inner = innerRaw.trim()
                    val isSimpleToken = inner.isNotEmpty() && inner.all {
                        it.isLetterOrDigit() || it == 'Δ' || it == 'π' || it in SUPERSCRIPT_MAP.values || it in SUBSCRIPT_MAP.values
                    }
                    val formatted = if (isSimpleToken) "$rootPrefix$inner" else "$rootPrefix($inner)"
                    s = s.substring(0, pos) + formatted + s.substring(nextIdx)
                    passes++
                    continue
                }
            }
            // Malformed \sqrt without braces: replace \sqrt with √
            s = s.substring(0, pos) + rootPrefix + s.substring(pos + 5)
            passes++
        }
        return s
    }

    private fun resolveFractions(input: String): String {
        var s = input
        val fracTokens = listOf("\\dfrac", "\\tfrac", "\\frac")
        var passes = 0
        while (passes < 25) {
            var matchPos = -1
            var matchedToken = ""
            for (tok in fracTokens) {
                val idx = s.indexOf(tok)
                if (idx != -1 && (matchPos == -1 || idx < matchPos)) {
                    matchPos = idx
                    matchedToken = tok
                }
            }
            if (matchPos == -1) break

            var cursor = matchPos + matchedToken.length
            while (cursor < s.length && s[cursor] == ' ') cursor++
            val numGroup = extractBracedGroup(s, cursor)
            if (numGroup == null) {
                s = s.substring(0, matchPos) + s.substring(matchPos + matchedToken.length)
                passes++
                continue
            }
            var denCursor = numGroup.second
            while (denCursor < s.length && s[denCursor] == ' ') denCursor++
            val denGroup = extractBracedGroup(s, denCursor)
            if (denGroup == null) {
                s = s.substring(0, matchPos) + numGroup.first + s.substring(numGroup.second)
                passes++
                continue
            }

            val num = numGroup.first.trim()
            val den = denGroup.first.trim()

            val numNeedsParens = hasTopLevelAddSubOrSpace(num)
            val denNeedsParens = hasTopLevelAddSubOrSpace(den) || (den.length > 1 && !den.all { it.isDigit() })

            val numFmt = if (numNeedsParens) "($num)" else num
            val denFmt = if (denNeedsParens) "($den)" else den
            val compact = !numNeedsParens && !denNeedsParens && num.length <= 3 && den.length <= 3
            val joined = if (compact) "$numFmt/$denFmt" else "$numFmt / $denFmt"

            s = s.substring(0, matchPos) + joined + s.substring(denGroup.second)
            passes++
        }
        return s
    }

    private fun hasTopLevelAddSubOrSpace(expr: String): Boolean {
        var depth = 0
        for (idx in expr.indices) {
            val c = expr[idx]
            when (c) {
                '(', '[', '{' -> depth++
                ')', ']', '}' -> if (depth > 0) depth--
                '+', '-', '±', '∓', '=' -> if (depth == 0 && idx > 0) return true
                ' ' -> if (depth == 0) return true
            }
        }
        return false
    }

    private fun resolveExponents(input: String, preserveSpanMarkers: Boolean): String {
        var s = input
        // 1. Braced exponents: ^{...}
        var passes = 0
        while (passes < 40) {
            val idx = s.indexOf("^{")
            if (idx == -1) break
            val group = extractBracedGroup(s, idx + 1)
            if (group == null) break
            val formatted = toUnicodeSuperscriptOrFallback(group.first.trim(), preserveSpanMarkers)
            s = s.substring(0, idx) + formatted + s.substring(group.second)
            passes++
        }

        // 2. Parenthesized exponents: ^(...)
        s = Regex("""(?<=[A-Za-z0-9)\]₀₁₂₃₄₅₆₇₈₉])\^\(([^()\n]{1,15})\)""").replace(s) { m ->
            toUnicodeSuperscriptOrFallback(m.groupValues[1].trim(), preserveSpanMarkers)
        }

        // 3. Simple unbraced exponents: x^2, (-5)^2, 10^-3, 2^n, x₁^2
        s = Regex("""(?<=[A-Za-z0-9)\]₀₁₂₃₄₅₆₇₈₉])\^([+-]?\d+|[a-zA-Z])(?![a-zA-Z])""").replace(s) { m ->
            toUnicodeSuperscriptOrFallback(m.groupValues[1], preserveSpanMarkers)
        }
        return s
    }

    private fun resolveSubscripts(input: String, preserveSpanMarkers: Boolean): String {
        var s = input
        // 1. Braced subscripts: _{...}
        var passes = 0
        while (passes < 40) {
            val idx = s.indexOf("_{")
            if (idx == -1) break
            val group = extractBracedGroup(s, idx + 1)
            if (group == null) break
            val formatted = toUnicodeSubscriptOrFallback(group.first.trim(), preserveSpanMarkers)
            s = s.substring(0, idx) + formatted + s.substring(group.second)
            passes++
        }

        // 2. Numeric math/chemical subscripts on 1-2 letter symbols, ')', or superscripts: x_1 -> x₁, H_2SO_4 -> H₂SO₄
        s = Regex("""(?<![A-Za-z])([A-Za-z]{1,2}|[⁰¹²³⁴⁵⁶⁷⁸⁹]+|\))_(\d+)""").replace(s) { m ->
            m.groupValues[1] + toUnicodeSubscriptOrFallback(m.groupValues[2], preserveSpanMarkers)
        }

        // 3. Single-letter variable with single-letter index: a_n -> aₙ, x_i -> xᵢ (without touching user_id)
        s = Regex("""(?<![A-Za-z])([A-Za-z])_([ijnkmr])(?![A-Za-z0-9])""").replace(s) { m ->
            m.groupValues[1] + toUnicodeSubscriptOrFallback(m.groupValues[2], preserveSpanMarkers)
        }

        return s
    }

    private fun toUnicodeSuperscriptOrFallback(exp: String, preserveSpanMarkers: Boolean): String {
        if (exp.isEmpty()) return ""
        val cleanExp = exp.replace(" ", "")
        if (cleanExp.all { it in SUPERSCRIPT_MAP }) {
            return cleanExp.map { SUPERSCRIPT_MAP[it]!! }.joinToString("")
        }
        return if (preserveSpanMarkers) {
            "${MARKER_START}SUP:$exp${MARKER_END}"
        } else {
            "^($exp)"
        }
    }

    private fun toUnicodeSubscriptOrFallback(sub: String, preserveSpanMarkers: Boolean): String {
        if (sub.isEmpty()) return ""
        val cleanSub = sub.replace(" ", "")
        if (cleanSub.all { it in SUBSCRIPT_MAP }) {
            return cleanSub.map { SUBSCRIPT_MAP[it]!! }.joinToString("")
        }
        return if (preserveSpanMarkers) {
            "${MARKER_START}SUB:$sub${MARKER_END}"
        } else {
            "_($sub)"
        }
    }
}
