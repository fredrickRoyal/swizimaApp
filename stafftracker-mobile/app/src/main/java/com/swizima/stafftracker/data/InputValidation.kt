package com.swizima.stafftracker.data

import android.util.Patterns

data class CountryDialCode(
    val code: String,
    val dial: String,
    val flag: String,
    val name: String,
    val expectedLocalDigits: Int? = null
)

object InputValidation {
    val COUNTRY_DIAL_CODES = listOf(
        CountryDialCode("UG", "+256", "\uD83C\uDDFA\uD83C\uDDEC", "Uganda", expectedLocalDigits = 9),
        CountryDialCode("KE", "+254", "\uD83C\uDDF0\uD83C\uDDEA", "Kenya", expectedLocalDigits = 9),
        CountryDialCode("TZ", "+255", "\uD83C\uDDF9\uD83C\uDDFF", "Tanzania", expectedLocalDigits = 9),
        CountryDialCode("RW", "+250", "\uD83C\uDDF7\uD83C\uDDFC", "Rwanda", expectedLocalDigits = 9),
        CountryDialCode("SS", "+211", "\uD83C\uDDF8\uD83C\uDDF8", "South Sudan", expectedLocalDigits = 9),
        CountryDialCode("CD", "+243", "\uD83C\uDDE8\uD83C\uDDE9", "DR Congo", expectedLocalDigits = 9),
        CountryDialCode("ZA", "+27", "\uD83C\uDDFF\uD83C\uDDE6", "South Africa", expectedLocalDigits = 9),
        CountryDialCode("GB", "+44", "\uD83C\uDDEC\uD83C\uDDE7", "United Kingdom"),
        CountryDialCode("US", "+1", "\uD83C\uDDFA\uD83C\uDDF8", "United States")
    )

    fun normalizeEmail(raw: String): String = raw.trim().lowercase()

    fun isValidEmail(raw: String): Boolean {
        val clean = raw.trim()
        return clean.isNotEmpty() && Patterns.EMAIL_ADDRESS.matcher(clean).matches()
    }

    fun formatPhoneNumber(dial: String, rawLocal: String): String {
        val clean = rawLocal.trim().replace(Regex("[\\s\\-()]"), "")
        if (clean.isEmpty()) return ""
        if (clean.startsWith("+")) return clean
        return dial.trim() + clean.trimStart('0')
    }

    /**
     * Returns an error message if the phone number is invalid, or null when valid.
     */
    fun validatePhoneNumber(country: CountryDialCode, rawLocal: String): String? {
        val trimmed = rawLocal.trim()
        if (trimmed.isEmpty()) return "Phone number is required."

        val clean = trimmed.replace(Regex("[\\s\\-()]"), "")
        if (clean.isEmpty()) return "Phone number is required."

        if (clean.startsWith("+")) {
            val digits = clean.substring(1)
            if (!digits.all { it.isDigit() }) {
                return "Phone number must contain digits only."
            }
            if (digits.length !in 7..15) {
                return "Enter a valid phone number including country code."
            }
            return null
        }

        if (!clean.all { it.isDigit() }) {
            return "Phone number must contain digits only."
        }

        val subscriberDigits = clean.trimStart('0')
        val expected = country.expectedLocalDigits
        if (expected != null) {
            if (subscriberDigits.length != expected) {
                return "Enter a valid $expected-digit ${country.name} phone number (e.g. 700 000 000)."
            }
        } else if (subscriberDigits.length !in 7..12) {
            return "Enter a valid phone number for ${country.name}."
        }

        val dialDigits = country.dial.removePrefix("+")
        if ((dialDigits.length + subscriberDigits.length) > 15) {
            return "Phone number is too long."
        }
        return null
    }

    fun splitPhoneAndCountry(rawPhone: String): Pair<CountryDialCode, String> {
        val clean = rawPhone.trim().replace(Regex("[\\s\\-()]"), "")
        if (clean.startsWith("+")) {
            val match = COUNTRY_DIAL_CODES
                .sortedByDescending { it.dial.length }
                .firstOrNull { clean.startsWith(it.dial) }
            if (match != null) {
                return match to clean.removePrefix(match.dial)
            }
        }
        return COUNTRY_DIAL_CODES.first() to clean
    }
}
