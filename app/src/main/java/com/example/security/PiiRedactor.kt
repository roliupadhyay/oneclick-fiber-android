package com.example.security

/**
 * Redacts personally identifiable information (PII) and credentials before writing
 * diagnostic messages to Logcat or error reporters.
 */
object PiiRedactor {
  private val EMAIL_REGEX = Regex("[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}")
  private val PHONE_REGEX = Regex("(?:\\+?91[\\s\\-]?)?[6-9]\\d{9}\\b")
  private val CREDENTIAL_URL_REGEX = Regex("(rtsps?|https?)://([^/\\s:@]+):([^/\\s@]+)@")
  private val OTP_FIELD_REGEX =
    Regex("(?i)(\"?(?:otp|verifyCode|password|newPassword|token|pin)\"?\\s*[:=]\\s*\"?)[^\\s,\"'}&]+")
  private val VERIFICATION_ID_REGEX = Regex("(?i)(verification[_\\s]?id[\"']?\\s*[:=]\\s*[\"']?)[^\\s,\"')]+")

  fun maskPhone(phone: String?): String {
    val digits = phone.orEmpty().filter(Char::isDigit).takeLast(10)
    return if (digits.length >= 4) "******${digits.takeLast(4)}" else "****"
  }

  fun maskEmail(email: String?): String {
    val raw = email.orEmpty().trim()
    val atIdx = raw.indexOf('@')
    if (atIdx <= 0) return if (raw.isBlank()) "" else "***"
    val domain = raw.substring(atIdx)
    return "${raw.first()}***$domain"
  }

  fun maskUserId(userId: String?): String {
    val clean = userId.orEmpty().trim()
    if (clean.isBlank()) return ""
    return if (clean.length <= 4) "***" else "${clean.take(2)}***${clean.takeLast(2)}"
  }

  fun redact(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    var output = raw
    output = CREDENTIAL_URL_REGEX.replace(output) { match ->
      "${match.groupValues[1]}://***:***@"
    }
    output = OTP_FIELD_REGEX.replace(output) { match ->
      "${match.groupValues[1]}[REDACTED]"
    }
    output = VERIFICATION_ID_REGEX.replace(output) { match ->
      "${match.groupValues[1]}[REDACTED]"
    }
    output = EMAIL_REGEX.replace(output) { match ->
      maskEmail(match.value)
    }
    output = PHONE_REGEX.replace(output) { match ->
      maskPhone(match.value)
    }
    return output
  }
}
