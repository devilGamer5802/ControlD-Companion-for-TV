package com.hatcorp.controldqs.setup

import java.util.Locale

/**
 * Pure parsing and validation for what the user types on the setup screen.
 *
 * People rarely retype a Resolver ID exactly, so besides a bare ID we accept:
 *  - a DoH link copied from the Control D dashboard: `https://dns.controld.com/abcd1234/living-room-tv`
 *  - a free resolver link: `https://freedns.controld.com/x-hagezi-ultimate`
 *  - the ctrld one-liner argument: `--cd abcd1234` or `--cd=abcd1234`
 *
 * Kept free of Android classes so it can be unit-tested on the JVM.
 */
object ResolverInput {

    /** Lower-case letters, digits and inner dashes, e.g. `abcd1234ef` or `x-hagezi-ultimate`. */
    private val RESOLVER_ID = Regex("^[a-z0-9](?:[a-z0-9-]{0,62}[a-z0-9])?$")

    private val CD_FLAG = Regex("""--cd(?:=|\s+)([A-Za-z0-9-]+)""")
    private val CONTROLD_HOSTS = setOf("dns.controld.com", "freedns.controld.com")

    const val MAX_CLIENT_NAME = 63

    data class Parsed(val resolverId: String, val clientName: String?)

    sealed interface Result {
        data class Valid(val resolverId: String, val clientName: String?) : Result
        data object Empty : Result
        data object InvalidResolverId : Result
    }

    /** Extracts a resolver ID (and an embedded client name, if the input was a DoH link). */
    fun parse(raw: String): Parsed? {
        val text = raw.trim()
        if (text.isEmpty()) return null

        CD_FLAG.find(text)?.let { return Parsed(normaliseId(it.groupValues[1]), null) }

        if (text.contains("://") || CONTROLD_HOSTS.any { text.startsWith("$it/", ignoreCase = true) }) {
            val withoutScheme = text.substringAfter("://", text)
            val host = withoutScheme.substringBefore('/').substringBefore(':').lowercase(Locale.ROOT)
            if (host !in CONTROLD_HOSTS) return null
            val segments = withoutScheme.substringAfter('/', "")
                .substringBefore('?')
                .substringBefore('#')
                .split('/')
                .filter { it.isNotBlank() }
            val id = segments.getOrNull(0) ?: return null
            return Parsed(normaliseId(id), segments.getOrNull(1)?.let(::sanitiseClientName)?.ifEmpty { null })
        }

        return Parsed(normaliseId(text), null)
    }

    /** Validates the two form fields together. The client name typed by the user wins over one in a link. */
    fun validate(resolverField: String, clientField: String): Result {
        if (resolverField.isBlank()) return Result.Empty
        val parsed = parse(resolverField) ?: return Result.InvalidResolverId
        if (!isValidResolverId(parsed.resolverId)) return Result.InvalidResolverId
        val client = sanitiseClientName(clientField).ifEmpty { parsed.clientName }
        return Result.Valid(parsed.resolverId, client)
    }

    fun isValidResolverId(id: String): Boolean = RESOLVER_ID.matches(id)

    /**
     * Control D shows client names in the dashboard and ctrld sends them as a hostname-like label,
     * so keep letters, digits and dashes only: "Living Room TV" -> "Living-Room-TV".
     */
    fun sanitiseClientName(raw: String): String =
        raw.trim()
            .replace(Regex("[\\s_.]+"), "-")
            .replace(Regex("[^A-Za-z0-9-]"), "")
            .replace(Regex("-{2,}"), "-")
            .trim('-')
            .take(MAX_CLIENT_NAME)
            .trimEnd('-')

    private fun normaliseId(id: String): String = id.trim().trim('/').lowercase(Locale.ROOT)
}
