package com.giulio.contacts2xls.data

/** Il più corto che si riconosce senza prefisso internazionale: sotto, due numeri diversi finirebbero uguali. */
private const val SHORTEST_NATIONAL = 6

/** Un prefisso internazionale ha al massimo tre cifre. */
private const val LONGEST_COUNTRY_CODE = 3

/** Da qui in su un numero può avere davanti il prefisso internazionale anche se non lo dice. */
private const val SHORTEST_WITH_COUNTRY = 11

/**
 * Un numero ridotto a quello che si compone: «+39 333 123-4567» e «0039 3331234567» sono lo stesso. Resta fuori quello
 * che si digita dopo la risposta, cioè tutto ciò che segue una virgola o un punto e virgola.
 */
class Dialed private constructor(private val digits: String, private val international: Boolean) {

    /** Uguale per due numeri che potrebbero essere lo stesso: serve a non confrontarli tutti con tutti. */
    val key: String = digits.takeLast(SHORTEST_NATIONAL)

    /** Senza la cifra che si compone solo dall'interno: lo 0 di gran parte d'Europa, l'1 del Nord America. */
    private val withoutTrunk: String =
        if (digits.startsWith('0') || digits.startsWith('1') && digits.length == 11) digits.drop(1) else digits

    /** Se chiamano lo stesso telefono, anche quando il prefisso internazionale ce l'ha solo uno dei due. */
    fun sameAs(other: Dialed): Boolean = when {
        digits == other.digits -> true
        international && other.international -> false
        international -> endsLike(other)
        other.international -> other.endsLike(this)
        else -> withoutTrunk == other.withoutTrunk || hidesCountryOf(other) || other.hidesCountryOf(this)
    }

    /** Scritto in Excel senza apostrofo, «+39 333 1234567» diventa un numero vero, e il «+» sparisce. */
    private fun hidesCountryOf(national: Dialed): Boolean =
        digits.length >= SHORTEST_WITH_COUNTRY && national.digits.length >= SHORTEST_WITH_COUNTRY - 2 && endsLike(national)

    private fun endsLike(national: Dialed): Boolean =
        listOf(national.digits, national.withoutTrunk).any { local ->
            local.length >= SHORTEST_NATIONAL &&
                digits.length - local.length <= LONGEST_COUNTRY_CODE &&
                digits.endsWith(local)
        }

    companion object {

        /** null se in [text] non c'è niente da comporre. */
        fun of(text: String): Dialed? {
            // Davanti può esserci una parentesi, «Tel.», o un segno invisibile che copiando il numero è rimasto attaccato.
            val number = text.dropWhile { it != '+' && !it.isDialed() }.takeWhile { it != ',' && it != ';' }.replace(ZERO_FROM_INSIDE, "$1")
            val dialed = number.filter { it.isDialed() }
            return when {
                dialed.none { it.isAsciiDigit() } -> null
                number.startsWith('+') -> Dialed(dialed, international = true)
                dialed.startsWith("00") -> Dialed(dialed.drop(2), international = true)
                else -> Dialed(dialed, international = false)
            }
        }
    }
}

/** Vero se [text] è scritto come un numero di telefono, e non è un nome, un indirizzo, una data o un prezzo. */
fun looksLikeNumber(text: String): Boolean =
    text.count { it.isAsciiDigit() } in 3..17 &&
        text.all { it.isAsciiDigit() || it in PHONE_PUNCTUATION || it.isWhitespace() || it.category == CharCategory.FORMAT } &&
        !DATE.matches(text.trim()) && !PRICE.matches(text.trim())

/** Come sopra, ma non basta uno corto come il 187. */
fun looksLikeFullNumber(text: String): Boolean = looksLikeNumber(text) && text.count { it.isAsciiDigit() } >= SHORTEST_NATIONAL

/** Lo spazio che non va a capo arriva dai numeri copiati da una pagina web. */
private const val PHONE_PUNCTUATION = "+-–/().,;*#\u00A0"

private val DATE = Regex("""\d{1,4}[-/.]\d{1,2}[-/.]\d{1,4}""")

/** «1250.75» o «1.250,75». */
private val PRICE = Regex("""-?(?:\d+|\d{1,3}(?:\.\d{3})+)[.,]\d{1,2}""")

/** «+44 (0)20 7946 0958»: da fuori quello zero non si compone. In Italia invece sì, sempre. */
private val ZERO_FROM_INSIDE = Regex("""^((?:\+|00)(?!39)[^(]*)\(0\)""")

internal fun Char.isAsciiDigit() = this in '0'..'9'

private fun Char.isDialed() = isAsciiDigit() || this == '*' || this == '#'
