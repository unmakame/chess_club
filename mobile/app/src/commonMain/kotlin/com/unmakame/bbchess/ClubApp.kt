package com.unmakame.bbchess

internal fun serverOrigin(input: String): String? {
    val match = Regex("""https://([a-z0-9]+(?:[.-][a-z0-9]+)*)(?::([0-9]{1,5}))?/?""",
        RegexOption.IGNORE_CASE).matchEntire(input.trim()) ?: return null
    val port = match.groupValues[2]
    if (port.isNotEmpty() && port.toInt() !in 1..65535) return null
    val host = match.groupValues[1].lowercase()
    return "https://" + host + if (port.isEmpty() || port == "443") "" else ":" + port.toInt()
}

internal fun isClubUrl(url: String, server: String): Boolean =
    url == server || url.startsWith("$server/") || url.startsWith("$server?")
