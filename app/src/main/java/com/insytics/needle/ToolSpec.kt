package com.insytics.needle

import org.json.JSONArray
import org.json.JSONObject

/**
 * Describes one tool for the Needle engine, mirroring the JSON-Schema shape
 * that the Python `@needle.tool` decorator produces:
 *
 *   { "name": "...", "description": "...", "parameters": { "type":"object",
 *     "properties": {...}, "required": [...] } }
 *
 * Kotlin builds the schema from these data classes so the JNI layer never has
 * to construct JSON by hand.
 */
data class ToolParam(
    val name: String,
    val type: String,          // "string" | "integer" | "number" | "boolean" | "array"
    val description: String = "",
    val enum: List<String>? = null,
    val required: Boolean = false
)

data class ToolSpec(
    val name: String,
    val description: String,
    val params: List<ToolParam> = emptyList()
) {
    /** Serialize this tool to the Needle JSON-Schema object. */
    fun toJson(): JSONObject {
        val properties = JSONObject()
        val required = JSONArray()
        for (p in params) {
            val obj = JSONObject()
            obj.put("type", p.type)
            if (p.description.isNotEmpty()) obj.put("description", p.description)
            if (p.enum != null) obj.put("enum", JSONArray(p.enum))
            properties.put(p.name, obj)
            if (p.required) required.put(p.name)
        }
        val parameters = JSONObject()
        parameters.put("type", "object")
        parameters.put("properties", properties)
        if (required.length() > 0) parameters.put("required", required)

        val out = JSONObject()
        out.put("name", name)
        out.put("description", description)
        out.put("parameters", parameters)
        return out
    }
}

/** Build the full tools JSON array string from a list of specs. */
fun toolsJson(vararg specs: ToolSpec): String {
    val arr = JSONArray()
    for (s in specs) arr.put(s.toJson())
    return arr.toString()
}
