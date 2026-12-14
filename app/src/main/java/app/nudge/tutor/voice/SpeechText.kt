package app.nudge.tutor.voice

/**
 * Turns a tutor answer (Markdown with LaTeX formulas) into text that a speech engine reads
 * well: Markdown symbols are dropped and formulas are spelled out ("x al quadrato", "a fratto b").
 * Italian and English.
 */
object SpeechText {

    private class Words(
        val plus: String, val minus: String, val times: String, val divided: String, val equals: String,
        val notEquals: String, val less: String, val greater: String, val lessEq: String, val greaterEq: String,
        val approx: String, val plusMinus: String, val over: String, val squared: String, val cubed: String,
        val power: String, val sqrt: String, val root: String, val sub: String, val open: String, val close: String,
        val infinity: String, val percent: String, val degrees: String, val arrow: String,
        val greek: Map<String, String>, val functions: Map<String, String>,
    )

    private val GREEK_IT = mapOf(
        "alpha" to "alfa", "beta" to "beta", "gamma" to "gamma", "delta" to "delta", "Delta" to "delta",
        "epsilon" to "epsilon", "varepsilon" to "epsilon", "theta" to "teta", "lambda" to "lambda", "mu" to "mi",
        "pi" to "pi greco", "rho" to "ro", "sigma" to "sigma", "Sigma" to "sommatoria", "tau" to "tau",
        "phi" to "fi", "varphi" to "fi", "omega" to "omega", "Omega" to "omega",
    )
    private val GREEK_EN = GREEK_IT.mapValues { (k, _) -> if (k == "Sigma") "sum" else k.lowercase().removePrefix("var") }

    private val IT = Words(
        plus = "più", minus = "meno", times = "per", divided = "diviso", equals = "uguale", notEquals = "diverso da",
        less = "minore di", greater = "maggiore di", lessEq = "minore o uguale a", greaterEq = "maggiore o uguale a",
        approx = "circa uguale a", plusMinus = "più o meno", over = "fratto", squared = "al quadrato", cubed = "al cubo",
        power = "elevato alla", sqrt = "radice quadrata di", root = "radice", sub = "", open = "aperta parentesi",
        close = "chiusa parentesi", infinity = "infinito", percent = "per cento", degrees = "gradi", arrow = "implica",
        greek = GREEK_IT,
        functions = mapOf("sin" to "seno di", "cos" to "coseno di", "tan" to "tangente di", "log" to "logaritmo di", "ln" to "logaritmo naturale di", "lim" to "limite"),
    )
    private val EN = Words(
        plus = "plus", minus = "minus", times = "times", divided = "divided by", equals = "equals", notEquals = "is not equal to",
        less = "is less than", greater = "is greater than", lessEq = "is less than or equal to", greaterEq = "is greater than or equal to",
        approx = "is approximately", plusMinus = "plus or minus", over = "over", squared = "squared", cubed = "cubed",
        power = "to the power of", sqrt = "the square root of", root = "root", sub = "", open = "open bracket",
        close = "close bracket", infinity = "infinity", percent = "percent", degrees = "degrees", arrow = "implies",
        greek = GREEK_EN,
        functions = mapOf("sin" to "sine of", "cos" to "cosine of", "tan" to "tangent of", "log" to "log of", "ln" to "natural log of", "lim" to "limit"),
    )

    private fun words(language: String) = if (language.lowercase().startsWith("en")) EN else IT

    /** Speakable text for a whole answer. */
    fun fromMarkdown(markdown: String, language: String): String {
        val w = words(language)
        val formulas = Regex("""\$\$([\s\S]+?)\$\$|\\\[([\s\S]+?)\\\]|\\\(([\s\S]+?)\\\)|\$([^\s$](?:[^$\n]*?[^\s$\\])?)\$""")
        val withFormulas = formulas.replace(markdown) { m ->
            val tex = m.groupValues.drop(1).first { it.isNotEmpty() }
            " " + latex(tex, w) + " "
        }
        return cleanMarkdown(withFormulas)
    }

    /** Spells out one LaTeX formula. */
    fun formula(tex: String, language: String): String = latex(tex, words(language))

    private fun cleanMarkdown(text: String): String = text
        .replace(Regex("""```[\s\S]*?```"""), " ")
        .replace(Regex("""(?m)^\s{0,3}#{1,6}\s*"""), "")
        .replace(Regex("""(?m)^\s*[-*+]\s+"""), "")
        .replace(Regex("""(?m)^\s*(\d+)[.)]\s+"""), "$1. ")
        .replace(Regex("""\*\*|__|\*|`|~~|^>\s?""", RegexOption.MULTILINE), "")
        .replace(Regex("""\|"""), ", ")
        .replace(Regex("""[ \t]+"""), " ")
        .replace(Regex("""\s*\n\s*"""), "\n")
        .trim()

    /** Reads `{...}` starting at [start] (which must be '{'); returns content and the index after '}'. */
    private fun group(s: String, start: Int): Pair<String, Int> {
        if (start >= s.length) return "" to start
        if (s[start] != '{') return s[start].toString() to start + 1
        var depth = 0
        for (i in start until s.length) {
            when (s[i]) {
                '{' -> depth++
                '}' -> if (--depth == 0) return s.substring(start + 1, i) to i + 1
            }
        }
        return s.substring(start + 1) to s.length
    }

    private fun latex(tex: String, w: Words): String {
        val out = StringBuilder()
        var i = 0
        val s = tex.trim()
        fun say(part: String) {
            if (part.isBlank()) return
            if (out.isNotEmpty() && !out.endsWith(" ")) out.append(' ')
            out.append(part.trim())
        }
        while (i < s.length) {
            val c = s[i]
            when {
                c == '\\' -> {
                    var j = i + 1
                    while (j < s.length && s[j].isLetter()) j++
                    val name = s.substring(i + 1, j).ifEmpty { if (j < s.length) s[j].toString().also { j++ } else "" }
                    i = j
                    when (name) {
                        "frac", "dfrac", "tfrac" -> {
                            val (num, a) = group(s, i)
                            val (den, b) = group(s, a)
                            i = b
                            say("${latex(num, w)} ${w.over} ${latex(den, w)}")
                        }
                        "sqrt" -> {
                            var index: String? = null
                            if (i < s.length && s[i] == '[') {
                                val end = s.indexOf(']', i).takeIf { it > 0 } ?: s.length
                                index = s.substring(i + 1, end)
                                i = (end + 1).coerceAtMost(s.length)
                            }
                            val (arg, b) = group(s, i)
                            i = b
                            say(if (index == null) "${w.sqrt} ${latex(arg, w)}" else "${w.root} ${latex(index, w)} di ${latex(arg, w)}".replace(" di ", if (w === EN) " of " else " di "))
                        }
                        "cdot", "times" -> say(w.times)
                        "div" -> say(w.divided)
                        "pm" -> say(w.plusMinus)
                        "le", "leq" -> say(w.lessEq)
                        "ge", "geq" -> say(w.greaterEq)
                        "ne", "neq" -> say(w.notEquals)
                        "approx", "simeq" -> say(w.approx)
                        "infty" -> say(w.infinity)
                        "to", "rightarrow", "Rightarrow", "implies" -> say(w.arrow)
                        "circ" -> say(w.degrees)
                        "%" -> say(w.percent)
                        "left", "right", "big", "Big", "bigl", "bigr", "displaystyle", "quad", "qquad", "," , ";", "!", " " -> Unit
                        "text", "mathrm", "mathbf", "mathit", "operatorname" -> {
                            val (arg, b) = group(s, i)
                            i = b
                            say(arg)
                        }
                        else -> say(w.greek[name] ?: w.functions[name] ?: name)
                    }
                }
                c == '^' -> {
                    val (exp, b) = group(s, i + 1)
                    i = b
                    say(
                        when (exp.trim()) {
                            "2" -> w.squared
                            "3" -> w.cubed
                            "\\circ" -> w.degrees
                            else -> "${w.power} ${latex(exp, w)}"
                        },
                    )
                }
                c == '_' -> {
                    val (sub, b) = group(s, i + 1)
                    i = b
                    say(latex(sub, w))
                }
                c == '{' || c == '}' -> i++
                c == '+' -> { say(w.plus); i++ }
                c == '-' -> { say(w.minus); i++ }
                c == '=' -> { say(w.equals); i++ }
                c == '<' -> { say(w.less); i++ }
                c == '>' -> { say(w.greater); i++ }
                c == '*' -> { say(w.times); i++ }
                c == '/' -> { say(w.divided); i++ }
                c == '(' || c == '[' -> { say(w.open); i++ }
                c == ')' || c == ']' -> { say(w.close); i++ }
                c == '%' -> { say(w.percent); i++ }
                c.isWhitespace() || c == '&' -> i++
                c.isDigit() || c == '.' || c == ',' -> {
                    var j = i
                    while (j < s.length && (s[j].isDigit() || ((s[j] == '.' || s[j] == ',') && j + 1 < s.length && s[j + 1].isDigit()))) j++
                    if (j == i) j = i + 1
                    say(s.substring(i, j))
                    i = j
                }
                else -> {
                    // Letters: variables are read one by one ("2x" -> "2 x"), words stay whole.
                    var j = i
                    while (j < s.length && s[j].isLetter()) j++
                    if (j == i) j = i + 1
                    val token = s.substring(i, j)
                    if (token.length <= 2) token.forEach { say(it.toString()) } else say(token)
                    i = j
                }
            }
        }
        return out.toString()
    }

    /** Splits long text at sentence ends, each at most [limit] characters. */
    fun chunks(text: String, limit: Int): List<String> {
        if (text.isBlank()) return emptyList()
        val parts = mutableListOf<String>()
        var rest = text.trim()
        while (rest.length > limit) {
            val cut = rest.lastIndexOfAny(charArrayOf('.', '!', '?', '\n'), limit - 1).takeIf { it > limit / 2 } ?: (limit - 1)
            parts += rest.substring(0, cut + 1).trim()
            rest = rest.substring(cut + 1).trim()
        }
        if (rest.isNotEmpty()) parts += rest
        return parts
    }
}
