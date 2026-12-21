package com.improvechess.text

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * Text decided outside the UI (coach advice, update errors, snackbar messages), kept as a
 * string resource plus arguments so it is translated when it is shown, in the language the
 * app is using at that moment. Arguments may be other [Msg]s, resolved first, or lists of
 * them, joined with commas.
 */
data class Msg(
    val id: Int,
    val args: List<Any> = emptyList(),
    /** For a plurals resource: the count that picks the form (one / few / many / other). */
    val quantity: Int? = null,
    /** Lower-case the result, for a skill or phase used inside a sentence. */
    val lower: Boolean = false,
) {
    fun lowercase() = copy(lower = true)

    fun resolve(res: Resources): String {
        val a = args.map { arg ->
            when (arg) {
                is Msg -> arg.resolve(res)
                is List<*> -> arg.joinToString(", ") { (it as? Msg)?.resolve(res) ?: it.toString() }
                else -> arg
            }
        }.toTypedArray()
        val s = if (quantity != null) res.getQuantityString(id, quantity, *a) else res.getString(id, *a)
        return if (lower) s.lowercase(res.configuration.locales[0]) else s
    }

    companion object {
        fun of(@StringRes id: Int, vararg args: Any) = Msg(id, args.toList())
        fun plural(@PluralsRes id: Int, count: Int, vararg args: Any) = Msg(id, args.toList(), quantity = count)
    }
}

@Composable
fun Msg.text(): String = resolve(LocalContext.current.resources)
