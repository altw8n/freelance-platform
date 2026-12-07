package com.freelanceplatform.backend.common

import java.net.URI
import java.net.URISyntaxException
import java.util.Locale
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException

private val localSuffixes = setOf("localhost", "local", "internal", "lan", "home", "test", "invalid", "example", "onion", "arpa")
private val publicDomain = Regex("""(?:[a-z0-9-]+\.)+[a-z][a-z0-9-]*""")

internal fun publicHttpsLink(value: String?): String? {
    val url = value?.trim()?.takeIf(String::isNotEmpty) ?: return null
    val uri = try {
        URI(url)
    } catch (_: URISyntaxException) {
        null
    }
    val host = uri?.host?.lowercase(Locale.ROOT)?.trimEnd('.')
    if (url.length > 2048 || uri?.scheme?.equals("https", ignoreCase = true) != true || uri.userInfo != null ||
        host == null || !publicDomain.matches(host) || host.substringAfterLast('.') in localSuffixes ||
        uri.port !in -1..65535
    ) {
        throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Укажите публичную ссылку, начинающуюся с https://")
    }
    return url
}
