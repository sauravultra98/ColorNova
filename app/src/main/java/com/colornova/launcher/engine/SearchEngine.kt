package com.colornova.launcher.engine

import android.content.pm.ShortcutInfo
import com.colornova.launcher.model.AppInfo
import com.colornova.launcher.model.GestureAction
import kotlin.math.pow

sealed class SearchResult {
    data class MathResult(val expression: String, val answer: String) : SearchResult()
    data class AppResult(val app: AppInfo, val displayLabel: String, val score: Int) : SearchResult()
    data class ShortcutResult(val app: AppInfo, val shortcut: ShortcutInfo, val label: String) : SearchResult()
    data class ActionResult(val title: String, val subtitle: String, val action: GestureAction) : SearchResult()
    data class WebResult(val query: String) : SearchResult()
}

object SearchEngine {

    fun search(queryRaw: String, appRepository: AppRepository): List<SearchResult> {
        val q = queryRaw.trim()
        if (q.isEmpty()) {
            return appRepository.getSuggestedApps(8).map {
                SearchResult.AppResult(it, appRepository.getDisplayLabel(it), 100)
            }
        }

        val results = mutableListOf<SearchResult>()

        // 1. Sesame-style inline calculator
        evaluateMath(q)?.let { answer ->
            results.add(SearchResult.MathResult(q, answer))
        }

        // 2. Matching Apps (prefix + initials + substring)
        val qLower = q.lowercase()
        val appMatches = mutableListOf<SearchResult.AppResult>()
        for (app in appRepository.allApps) {
            val label = appRepository.getDisplayLabel(app)
            val labelLower = label.lowercase()
            val score = when {
                labelLower == qLower -> 1000
                labelLower.startsWith(qLower) -> 800
                matchesInitials(labelLower, qLower) -> 650
                labelLower.contains(qLower) -> 500
                fuzzySubsequence(labelLower, qLower) -> 300
                else -> 0
            }
            if (score > 0) {
                appMatches.add(SearchResult.AppResult(app, label, score))
            }
        }
        appMatches.sortByDescending { it.score }
        results.addAll(appMatches.take(12))

        // 3. App Shortcuts from top matching apps
        for (match in appMatches.take(3)) {
            val shortcuts = appRepository.getAppShortcuts(match.app)
            for (sc in shortcuts) {
                val scLabel = sc.shortLabel?.toString() ?: sc.longLabel?.toString() ?: continue
                results.add(SearchResult.ShortcutResult(match.app, sc, "${match.displayLabel}: $scLabel"))
            }
        }

        // 4. Launcher Quick Actions
        val quickActions = listOf(
            Triple("Launcher Settings", "Customize ColorOS 17 & Nova features", GestureAction.OPEN_SETTINGS),
            Triple("Edit Home Screen", "Pages, widgets & transitions", GestureAction.EDIT_HOME),
            Triple("Icon Pull-Down", "ColorOS one-handed reachability", GestureAction.ICON_PULL_DOWN),
            Triple("Lock Screen", "Turn off screen immediately", GestureAction.LOCK_SCREEN),
            Triple("Notifications", "Expand status bar shade", GestureAction.EXPAND_NOTIFICATIONS)
        )
        for ((title, sub, action) in quickActions) {
            if (title.lowercase().contains(qLower) || sub.lowercase().contains(qLower)) {
                results.add(SearchResult.ActionResult(title, sub, action))
            }
        }

        // 5. Web search fallback
        results.add(SearchResult.WebResult(q))
        return results
    }

    private fun matchesInitials(label: String, query: String): Boolean {
        val words = label.split(' ', '-', '_').filter { it.isNotEmpty() }
        if (words.size < 2) return false
        val initials = words.map { it[0] }.joinToString("")
        return initials.startsWith(query)
    }

    private fun fuzzySubsequence(target: String, query: String): Boolean {
        if (query.length < 2) return false
        var qi = 0
        for (ch in target) {
            if (ch == query[qi]) {
                qi++
                if (qi == query.length) return true
            }
        }
        return false
    }

    fun evaluateMath(expr: String): String? {
        val cleaned = expr.replace(" ", "")
        if (cleaned.length < 3) return null
        if (!cleaned.any { it in "+-*/^%" }) return null
        if (!cleaned.all { it.isDigit() || it in "+-*/^%.()" }) return null

        return runCatching {
            val parser = object {
                var pos = -1
                var ch = 0

                fun nextChar() {
                    ch = if (++pos < cleaned.length) cleaned[pos].code else -1
                }

                fun eat(charToEat: Int): Boolean {
                    while (ch == ' '.code) nextChar()
                    if (ch == charToEat) {
                        nextChar()
                        return true
                    }
                    return false
                }

                fun parse(): Double {
                    nextChar()
                    val x = parseExpression()
                    if (pos < cleaned.length) throw IllegalArgumentException("Unexpected")
                    return x
                }

                fun parseExpression(): Double {
                    var x = parseTerm()
                    while (true) {
                        when {
                            eat('+'.code) -> x += parseTerm()
                            eat('-'.code) -> x -= parseTerm()
                            else -> return x
                        }
                    }
                }

                fun parseTerm(): Double {
                    var x = parseFactor()
                    while (true) {
                        when {
                            eat('*'.code) -> x *= parseFactor()
                            eat('/'.code) -> {
                                val d = parseFactor()
                                if (d == 0.0) throw ArithmeticException("Divide by zero")
                                x /= d
                            }
                            eat('%'.code) -> x %= parseFactor()
                            else -> return x
                        }
                    }
                }

                fun parseFactor(): Double {
                    if (eat('+'.code)) return parseFactor()
                    if (eat('-'.code)) return -parseFactor()
                    var x: Double
                    val startPos = pos
                    if (eat('('.code)) {
                        x = parseExpression()
                        if (!eat(')'.code)) throw IllegalArgumentException("Missing )")
                    } else if ((ch in '0'.code..'9'.code) || ch == '.'.code) {
                        while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                        x = cleaned.substring(startPos, pos).toDouble()
                    } else {
                        throw IllegalArgumentException("Unexpected char")
                    }
                    if (eat('^'.code)) x = x.pow(parseFactor())
                    return x
                }
            }
            val res = parser.parse()
            if (res.isNaN() || res.isInfinite()) return null
            if (res == res.toLong().toDouble()) res.toLong().toString() else "%.4f".format(res).trimEnd('0').trimEnd('.')
        }.getOrNull()
    }
}
