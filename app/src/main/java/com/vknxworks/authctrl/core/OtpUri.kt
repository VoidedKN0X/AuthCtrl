package com.vknxworks.authctrl.core

import java.net.URLEncoder

/**
 * otpauth:// links (the Key URI format every authenticator QR code uses), with Aegis's extensions:
 * `otpauth://steam/`, `otpauth://yaotp/` (Yandex, PIN in Base32) and `motp://` (secret in hex). Also
 * `encoder=steam` (KeePassXC's way of marking Steam codes).
 *
 * Parsed by hand (not with android.net.Uri) so it works the same in unit tests.
 */
object OtpUri {
    const val SCHEME = "otpauth"
    const val SCHEME_MOTP = "motp"
    const val SCHEME_MIGRATION = "otpauth-migration"

    fun isOtpUri(text: String): Boolean {
        val t = text.trim().lowercase()
        return t.startsWith("$SCHEME://") || t.startsWith("$SCHEME_MOTP://")
    }

    fun isMigrationUri(text: String): Boolean = text.trim().lowercase().startsWith("$SCHEME_MIGRATION://")

    /** Reads one link into a new entry (with a new UUID). */
    fun parse(text: String): Entry {
        val link = Link.parse(text.trim())
        val scheme = link.scheme
        if (scheme != SCHEME && scheme != SCHEME_MOTP) throw FormatException("Not an otpauth link")
        val q = link.query
        val encodedSecret = q["secret"] ?: throw FormatException("The link has no secret")
        var secret = if (scheme == SCHEME_MOTP) Hex.decode(encodedSecret) else Base32.decode(encodedSecret)
        if (secret.isEmpty()) throw FormatException("The link's secret is empty")

        var issuer = ""
        val type: OtpType = when {
            scheme == SCHEME_MOTP -> OtpType.MOTP
            link.host == "totp" && q["encoder"].equals("steam", ignoreCase = true) -> OtpType.STEAM
            link.host == "totp" -> OtpType.TOTP
            link.host == "hotp" -> OtpType.HOTP
            link.host == "steam" -> OtpType.STEAM
            link.host == "yaotp" -> OtpType.YANDEX
            else -> throw FormatException("Unsupported code type")
        }
        var pin: String? = null
        if (type == OtpType.YANDEX) {
            secret = Yandex.parseSecret(secret)
            pin = q["pin"]?.let { String(Base32.decode(it), Charsets.UTF_8) }
            issuer = "Yandex"
        }
        val counter = if (type == OtpType.HOTP) {
            q["counter"]?.trim()?.toLongOrNull() ?: throw FormatException("An HOTP link needs a counter")
        } else 0L

        // The label: "Issuer:Account" or just "Account" (issuer then from the parameter).
        val label = link.path.removePrefix("/")
        // "&" where the "?" belongs: the label holds a secret, which would become the account's name. Looked for before
        // decoding: a name that really has "&secret=" in it is written with %26 and %3D, and must come back from an export.
        if (link.rawPath.contains("&secret=", ignoreCase = true)) throw FormatException("The link is damaged")
        val name: String
        val colon = label.split(':')
        if (colon.size == 2) {
            issuer = colon[0].trim()
            name = colon[1].trim()
        } else {
            name = label
        }
        if (issuer.isEmpty()) issuer = q["issuer"]?.trim().orEmpty()

        val algo = q["algorithm"]?.let { Algo.parse(it) } ?: OtpInfo(type, secret).algo
        val digits = q["digits"]?.trim()?.let { it.toIntOrNull() ?: throw FormatException("Bad digits") }
            ?: if (type == OtpType.STEAM) 5 else OtpInfo.defaultDigits(type)
        val period = q["period"]?.trim()?.let { it.toIntOrNull() ?: throw FormatException("Bad period") }
            ?: OtpInfo.defaultPeriod(type)
        val info = OtpInfo(type, secret, if (type == OtpType.MOTP) Algo.MD5 else algo, digits, period, counter, pin)
        // A Yandex or mOTP link may come without its PIN; the PIN is then asked for before the entry is saved.
        if (type != OtpType.YANDEX && type != OtpType.MOTP) info.problem()?.let { throw FormatException(it) }
        return Entry(name = name, issuer = issuer, info = info)
    }

    /** The link for [entry], the same way Aegis writes it (so Aegis and other apps read it back). */
    fun build(entry: Entry): String {
        val info = entry.info
        val params = ArrayList<Pair<String, String>>()
        val sb = StringBuilder()
        if (info.type == OtpType.MOTP) {
            sb.append("$SCHEME_MOTP://")
            params += "secret" to Hex.encode(info.secret)
        } else {
            sb.append("$SCHEME://")
            when (info.type) {
                OtpType.STEAM -> sb.append("steam")
                OtpType.YANDEX -> sb.append("yaotp")
                OtpType.HOTP -> sb.append("hotp")
                else -> sb.append("totp")
            }
            if (info.type == OtpType.HOTP) params += "counter" to info.counter.toString()
            else params += "period" to info.period.toString()
            params += "digits" to info.digits.toString()
            params += "algorithm" to info.algo.id
            params += "secret" to Base32.encode(info.secret)
            if (info.type == OtpType.YANDEX && info.pin != null) params += "pin" to Base32.encode(info.pin.toByteArray(Charsets.UTF_8))
        }
        sb.append('/')
        if (entry.issuer.isNotEmpty()) {
            sb.append(encodePath(entry.issuer)).append(':').append(encodePath(entry.name))
            params += "issuer" to entry.issuer
        } else {
            sb.append(encodePath(entry.name))
        }
        sb.append('?')
        sb.append(params.joinToString("&") { (k, v) -> "$k=${encodeQuery(v)}" })
        return sb.toString()
    }

    private fun encodeQuery(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun encodePath(s: String) = encodeQuery(s).replace("%40", "@")
}

/** The parts of a link: scheme, host, path and query parameters (decoded). */
internal class Link(val scheme: String, val host: String, val path: String, val query: Map<String, String>, val rawPath: String = "") {
    companion object {
        fun parse(text: String): Link {
            val sep = text.indexOf("://")
            if (sep <= 0) throw FormatException("Not a link")
            val scheme = text.substring(0, sep).lowercase()
            var rest = text.substring(sep + 3)
            val hash = rest.indexOf('#')
            if (hash >= 0) rest = rest.substring(0, hash)
            val qi = rest.indexOf('?')
            val beforeQuery = if (qi >= 0) rest.substring(0, qi) else rest
            val queryText = if (qi >= 0) rest.substring(qi + 1) else ""
            val slash = beforeQuery.indexOf('/')
            val host = (if (slash >= 0) beforeQuery.substring(0, slash) else beforeQuery).lowercase()
            val path = if (slash >= 0) percentDecode(beforeQuery.substring(slash), plusIsSpace = false) else ""
            val query = LinkedHashMap<String, String>()
            for (part in queryText.split('&')) {
                if (part.isEmpty()) continue
                val eq = part.indexOf('=')
                val k = percentDecode(if (eq >= 0) part.substring(0, eq) else part, true).lowercase()
                val v = if (eq >= 0) percentDecode(part.substring(eq + 1), true) else ""
                if (k !in query) query[k] = v
            }
            return Link(scheme, host, path, query, beforeQuery)
        }

        fun percentDecode(s: String, plusIsSpace: Boolean): String {
            if ('%' !in s && !(plusIsSpace && '+' in s)) return s
            val out = java.io.ByteArrayOutputStream(s.length)
            var i = 0
            while (i < s.length) {
                val c = s[i]
                when {
                    c == '%' && i + 2 < s.length -> {
                        val v = s.substring(i + 1, i + 3).toIntOrNull(16)
                        if (v == null) {
                            out.write(c.code); i++
                        } else {
                            out.write(v); i += 3
                        }
                    }
                    c == '+' && plusIsSpace -> { out.write(' '.code); i++ }
                    else -> {
                        val bytes = c.toString().toByteArray(Charsets.UTF_8)
                        out.write(bytes, 0, bytes.size)
                        i++
                    }
                }
            }
            return String(out.toByteArray(), Charsets.UTF_8)
        }
    }
}
