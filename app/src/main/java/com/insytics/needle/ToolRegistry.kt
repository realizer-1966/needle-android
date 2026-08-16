package com.insytics.needle

import org.json.JSONObject

/**
 * A registry of runnable tools. The Needle engine returns JSON tool calls
 * (name + arguments); this class executes them against local state — exactly
 * the same loop as Python's `agent.run(...)`.
 *
 * In a real product these would drive smart-home hardware, sensors, etc. For
 * the PoC we keep two demonstrative tools: a virtual light switch and a
 * calculator.
 */
object ToolRegistry {

    private const val LIGHT_MAX = 100
    private const val LIGHT_MIN = 0

    /** A room's light state (in-memory for the PoC). */
    data class LightState(var on: Boolean, var brightness: Int)

    private val lights = mapOf(
        "kitchen" to LightState(on = false, brightness = 80),
        "living_room" to LightState(on = true, brightness = 100)
    )

    /** Schemas handed to the engine so it knows what it may call. */
    val specs: Array<ToolSpec> = arrayOf(
        ToolSpec(
            name = "set_lights",
            description = "Turn a room light on or off and set its brightness (0-100).",
            params = listOf(
                ToolParam("room", "string", "Which room: kitchen or living_room.", enum = listOf("kitchen", "living_room"), required = true),
                ToolParam("on", "boolean", "Whether the light should be on.", required = true),
                ToolParam("brightness", "integer", "Brightness 0-100.", required = false)
            )
        ),
        ToolSpec(
            name = "calculate",
            description = "Evaluate a simple arithmetic expression and return the result.",
            params = listOf(
                ToolParam("expression", "string", "Arithmetic expression like '2 + 3 * 4'.", required = true)
            )
        ),
        ToolSpec(
            name = "get_room_status",
            description = "Return the current on/off and brightness state of a room's light.",
            params = listOf(
                ToolParam("room", "string", "Which room: kitchen or living_room.", enum = listOf("kitchen", "living_room"), required = true)
            )
        )
    )

    /** The engine-facing tools JSON string. */
    fun schemaJson(): String = toolsJson(*specs)

    /** Human-readable snapshot of current light state (for the status panel). */
    fun statusText(): String = buildString {
        for ((room, s) in lights) {
            append("$room: ${if (s.on) "ON" else "OFF"} (${s.brightness}%)\n")
        }
    }.trimEnd()

    /**
     * Execute one tool call. Returns a JSON result object to feed back into
     * the engine. Never throws — errors become {"error": "..."}.
     */
    fun execute(name: String, arguments: JSONObject?): String {
        val args = arguments ?: JSONObject()
        return try {
            when (name) {
                "set_lights" -> setLights(args)
                "calculate" -> calculate(args)
                "get_room_status" -> getRoomStatus(args)
                else -> JSONObject().put("error", "unknown tool: $name").toString()
            }
        } catch (e: Exception) {
            JSONObject().put("error", e.message ?: e.toString()).toString()
        }
    }

    private fun room(name: String): LightState =
        lights[name] ?: throw IllegalArgumentException("unknown room: $name")

    private fun setLights(args: JSONObject): String {
        val s = room(args.getString("room"))
        val on = args.getBoolean("on")
        s.on = on
        if (args.has("brightness")) {
            s.brightness = args.getInt("brightness").coerceIn(LIGHT_MIN, LIGHT_MAX)
        }
        return JSONObject()
            .put("room", args.getString("room"))
            .put("on", s.on)
            .put("brightness", s.brightness)
            .put("ok", true)
            .toString()
    }

    private fun calculate(args: JSONObject): String {
        val expr = args.getString("expression").replace("[^0-9+\\-*/(). ]".toRegex(), "")
        if (expr.isEmpty()) throw IllegalArgumentException("invalid expression")
        return JSONObject()
            .put("expression", expr)
            .put("result", evalSafe(expr))
            .toString()
    }

    private fun getRoomStatus(args: JSONObject): String {
        val name = args.getString("room")
        val s = room(name)
        return JSONObject()
            .put("room", name)
            .put("on", s.on)
            .put("brightness", s.brightness)
            .toString()
    }

    // Tiny recursive-descent evaluator (no eval()).
    // Kotlin local functions can't forward-reference each other, so the
    // parser lives as a small internal class holding the position.
    private fun evalSafe(s: String): Double = ExprParser(s).parse()

    private class ExprParser(private val s: String) {
        private var i = 0
        private fun peek(): Char = if (i < s.length) s[i] else '\u0000'
        private fun next(): Char = s[i++]

        fun parse(): Double {
            val r = parseExpr()
            if (i != s.length) throw IllegalArgumentException("trailing chars")
            return r
        }

        private fun parseExpr(): Double {
            var v = parseTerm()
            while (true) {
                when (peek()) {
                    '+' -> { next(); v += parseTerm() }
                    '-' -> { next(); v -= parseTerm() }
                    else -> break
                }
            }
            return v
        }

        private fun parseTerm(): Double {
            var v = parseFactor()
            while (true) {
                when (peek()) {
                    '*' -> { next(); v *= parseFactor() }
                    '/' -> { next(); v /= parseFactor() }
                    else -> break
                }
            }
            return v
        }

        private fun parseFactor(): Double {
            if (peek() == '(') {
                next(); val v = parseExpr(); next() // consume ')'
                return v
            }
            val sb = StringBuilder()
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) sb.append(next())
            if (sb.isEmpty()) throw IllegalArgumentException("bad token at index $i")
            return sb.toString().toDouble()
        }
    }
}
