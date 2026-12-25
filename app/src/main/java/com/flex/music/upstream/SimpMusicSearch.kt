/*
 * SimpMusic - https://github.com/maxrave-dev/SimpMusic
 * Copyright (C) 2023-present maxrave-dev and contributors
 *
 * Licensed under the GNU General Public License v3.0 with additional terms
 * under section 7 (see the LICENSE file). In short:
 * - Do not use this code in closed-source or non-GPL software. Any software
 *   that includes it and is distributed must be released, with its full
 *   source code, under the GPL v3.
 * - Keep this notice intact and show "Based on SimpMusic by maxrave-dev"
 *   in the app's About or Credits screen.
 * - Give modified versions a different name, application ID and icon, and do
 *   not use the SimpMusic name or logo.
 * - Do not use this code to train, fine-tune or evaluate AI models.
 *
 * Violations will be reported, including DMCA takedown notices to the
 * hosting service or app store.
 */

// Modified for Flex: standalone edit-distance helper, no logging or remote search.
package com.flex.music.upstream

fun levenshtein(
    lhs: CharSequence,
    rhs: CharSequence,
): Int {
    val lhsLength = lhs.length
    val rhsLength = rhs.length

    var cost = IntArray(lhsLength + 1) { it }
    var newCost = IntArray(lhsLength + 1) { 0 }

    for (i in 1..rhsLength) {
        newCost[0] = i

        for (j in 1..lhsLength) {
            val editCost = if (lhs[j - 1] == rhs[i - 1]) 0 else 1

            val costReplace = cost[j - 1] + editCost
            val costInsert = cost[j] + 1
            val costDelete = newCost[j - 1] + 1

            newCost[j] = minOf(costInsert, costDelete, costReplace)
        }

        val swap = cost
        cost = newCost
        newCost = swap
    }

    return cost[lhsLength]
}

// LRCLIB core/src/text.rs, MIT (c) 2024 tranxuanthang.
// Kotlin adaptation: replace separators, remove apostrophes, collapse whitespace,
// preserve punctuation-only inputs. See THIRD_PARTY_NOTICES.md.
private val separators = """[`~!@#$%^&*()_|+\-=?;:",.<>\{\}\[\]\\/\x00\n]""".toRegex()
private val apostrophes = Regex("['’]")
private val whitespace = Regex("\\s+")
internal fun normalizeSearchText(input: String): String {
    val prepared = java.text.Normalizer.normalize(input, java.text.Normalizer.Form.NFC)
        .replace(separators, " ").replace(apostrophes, "").lowercase()
        .replace(whitespace, " ").trim()
    return prepared.ifEmpty { input.trim().lowercase() }
}

// Flex's local bounded typo matching. Exact and normalized substrings are preferred.
internal fun fuzzySearchFields(query: String, fields: List<String>): Int? {
    val q = normalizeSearchText(query)
    if (q.isBlank()) return 0
    val normalized = fields.map(::normalizeSearchText)
    if (normalized.any { it.contains(q) }) return 0
    if (q.length !in 3..64) return null
    val maxEdits = if (q.length < 7) 1 else 2
    val best = normalized.asSequence().flatMap { field ->
        (listOf(field) + field.split(' ')).asSequence()
    }.filter { token -> kotlin.math.abs(token.length - q.length) <= maxEdits }
        .map { token -> levenshtein(q, token) }.minOrNull()
    return best?.takeIf { it <= maxEdits }
}
