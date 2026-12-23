package org.foonix.feature.layout

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.foonix.core.model.FylLayout
import org.foonix.core.model.FylWidgetNode
import java.util.UUID

/**
 * Parser and serializer for Fooyin v0.16.2 `.fyl` JSON widget trees.
 *
 * Desktop `.fyl` format:
 * ```json
 * {
 *   "Name": "Ember",
 *   "Widgets": [
 *     {
 *       "SplitterVertical": {
 *         "ID": "...",
 *         "Locked": false,
 *         "State": "...",
 *         "Widgets": [
 *           { "LibraryTree": { "ID": "...", "State": "...", ... } }
 *         ]
 *       }
 *     }
 *   ]
 * }
 * ```
 */
object FylCodec {

    const val KEY_NAME = "Name"
    const val KEY_DESCRIPTION = "Description"
    const val KEY_LAYOUT_ID = "LayoutID"
    const val KEY_WIDGETS = "Widgets"
    const val KEY_ID = "ID"
    const val KEY_TITLE = "Title"
    const val KEY_LOCKED = "Locked"
    const val KEY_STATE = "State"
    const val KEY_WEIGHT = "Weight"
    const val KEY_MIN_SIZE_DP = "MinSizeDp"
    const val KEY_ORIENTATION = "Orientation"

    const val TYPE_SPLITTER_HORIZONTAL = "SplitterHorizontal"
    const val TYPE_SPLITTER_VERTICAL = "SplitterVertical"
    const val TYPE_TAB_STACK = "TabStack"

    private val prettyJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    private val compactJson = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
    }

    /**
     * Serializes a [FylLayout] to Fooyin v0.16.2 compatible `.fyl` JSON.
     */
    fun encode(layout: FylLayout, pretty: Boolean = true): String {
        val jsonObj = buildJsonObject {
            put(KEY_NAME, layout.name)
            if (layout.id.isNotBlank()) put(KEY_LAYOUT_ID, layout.id)
            if (layout.description.isNotBlank()) put(KEY_DESCRIPTION, layout.description)
            put(
                KEY_WIDGETS,
                buildJsonArray {
                    add(encodeNode(layout.root))
                },
            )
        }
        return if (pretty) {
            prettyJson.encodeToString(JsonObject.serializer(), jsonObj)
        } else {
            compactJson.encodeToString(JsonObject.serializer(), jsonObj)
        }
    }

    /**
     * Decodes a Fooyin v0.16.2 `.fyl` JSON string into a [FylLayout].
     * Supports both desktop Fooyin `.fyl` files (with a top-level `Name` and `Widgets` array)
     * and extended Foonix metadata (`LayoutID`, `Description`, `Weight`, `MinSizeDp`, `Title`).
     */
    fun decode(jsonText: String): Result<FylLayout> = runCatching {
        require(jsonText.isNotBlank()) { "Layout JSON must not be blank" }
        val element = compactJson.parseToJsonElement(jsonText)
        val obj = element as? JsonObject
            ?: throw IllegalArgumentException("Root `.fyl` value must be a JSON object")

        val name = obj[KEY_NAME]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: "Imported Layout"
        val description = obj[KEY_DESCRIPTION]?.jsonPrimitive?.contentOrNull.orEmpty()
        val id = obj[KEY_LAYOUT_ID]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
                .ifBlank { "layout_${UUID.randomUUID().toString().take(8)}" }

        val widgetsArray = obj[KEY_WIDGETS]?.jsonArray
            ?: throw IllegalArgumentException("Missing required `Widgets` array in `.fyl` file")

        val decodedChildren = widgetsArray.mapIndexed { index, childEl ->
            decodeWidgetEntry(childEl, fallbackIndex = index)
        }

        val root = when {
            decodedChildren.isEmpty() -> FylWidgetNode(
                id = "${id}_root",
                type = TYPE_SPLITTER_VERTICAL,
                title = name,
                orientation = "vertical",
            )
            decodedChildren.size == 1 -> decodedChildren.first()
            else -> FylWidgetNode(
                id = "${id}_root",
                type = TYPE_SPLITTER_VERTICAL,
                title = name,
                orientation = "vertical",
                children = decodedChildren,
            )
        }

        FylLayout(
            id = id,
            name = name,
            description = description,
            isBuiltIn = false,
            root = root,
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    private fun encodeNode(node: FylWidgetNode): JsonObject {
        val canonicalType = canonicalContainerType(node.type, node.orientation)
        val inner = buildJsonObject {
            put(KEY_ID, node.id)
            if (node.title.isNotBlank()) put(KEY_TITLE, node.title)

            val lockedValue = node.properties[KEY_LOCKED]?.toBooleanStrictOrNull() ?: false
            put(KEY_LOCKED, lockedValue)

            val stateValue = node.properties[KEY_STATE]
            if (stateValue != null) {
                put(KEY_STATE, stateValue)
            } else if (isContainerType(canonicalType)) {
                put(KEY_STATE, buildDefaultState(node))
            }

            if (node.weight != 1f) {
                put(KEY_WEIGHT, node.weight)
            }
            if (node.minSizeDp > 0) {
                put(KEY_MIN_SIZE_DP, node.minSizeDp)
            }
            if (isSplitterType(canonicalType)) {
                val effectiveOrientation = when (canonicalType) {
                    TYPE_SPLITTER_HORIZONTAL -> "horizontal"
                    TYPE_SPLITTER_VERTICAL -> "vertical"
                    else -> node.orientation
                }
                put(KEY_ORIENTATION, effectiveOrientation)
            }

            // Emit remaining widget config properties verbatim
            node.properties.forEach { (key, value) ->
                if (key !in RESERVED_KEYS) {
                    put(key, encodeSmartPrimitive(value))
                }
            }

            if (node.children.isNotEmpty() || isContainerType(canonicalType)) {
                put(
                    KEY_WIDGETS,
                    buildJsonArray {
                        node.children.forEach { child ->
                            add(encodeNode(child))
                        }
                    },
                )
            }
        }
        return buildJsonObject {
            put(canonicalType, inner)
        }
    }

    private fun decodeWidgetEntry(element: JsonElement, fallbackIndex: Int): FylWidgetNode {
        val wrapper = element as? JsonObject
            ?: throw IllegalArgumentException("Widget entry at index $fallbackIndex must be a JSON object")

        // Desktop Fooyin format: single-key wrapper { "WidgetType": { ... } }
        val entry = wrapper.entries.firstOrNull()
            ?: throw IllegalArgumentException("Empty widget object at index $fallbackIndex")

        val type = entry.key
        val config = entry.value as? JsonObject ?: JsonObject(emptyMap())

        val id = config[KEY_ID]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: "${type.lowercase()}_$fallbackIndex"
        val title = config[KEY_TITLE]?.jsonPrimitive?.contentOrNull.orEmpty()
        val weight = config[KEY_WEIGHT]?.jsonPrimitive?.floatOrNull
            ?: extractWeightFallback(config[KEY_STATE]?.jsonPrimitive?.contentOrNull)
            ?: 1f
        val minSizeDp = config[KEY_MIN_SIZE_DP]?.jsonPrimitive?.intOrNull ?: 0

        val orientation = when (type) {
            TYPE_SPLITTER_HORIZONTAL -> "horizontal"
            TYPE_SPLITTER_VERTICAL -> "vertical"
            else -> config[KEY_ORIENTATION]?.jsonPrimitive?.contentOrNull ?: "vertical"
        }

        val props = linkedMapOf<String, String>()
        config.forEach { (k, v) ->
            when (k) {
                KEY_ID, KEY_TITLE, KEY_WEIGHT, KEY_MIN_SIZE_DP, KEY_ORIENTATION, KEY_WIDGETS -> Unit
                KEY_LOCKED -> {
                    val locked = (v as? JsonPrimitive)?.booleanOrNull
                        ?: (v as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull()
                        ?: false
                    props[KEY_LOCKED] = locked.toString()
                }
                KEY_STATE -> {
                    props[KEY_STATE] = primitiveOrRaw(v)
                }
                else -> {
                    props[k] = primitiveOrRaw(v)
                }
            }
        }

        val children = (config[KEY_WIDGETS] as? JsonArray)
            ?.mapIndexed { idx, child -> decodeWidgetEntry(child, idx) }
            ?: emptyList()

        return FylWidgetNode(
            id = id,
            type = type,
            title = title,
            weight = weight.coerceAtLeast(0.05f),
            minSizeDp = minSizeDp.coerceAtLeast(0),
            orientation = orientation,
            properties = props,
            children = children,
        )
    }

    private fun canonicalContainerType(type: String, orientation: String): String = when (type) {
        "Splitter" -> if (orientation.equals("horizontal", ignoreCase = true)) {
            TYPE_SPLITTER_HORIZONTAL
        } else {
            TYPE_SPLITTER_VERTICAL
        }
        else -> type
    }

    fun isSplitterType(type: String): Boolean =
        type == TYPE_SPLITTER_HORIZONTAL || type == TYPE_SPLITTER_VERTICAL || type == "Splitter"

    fun isTabStackType(type: String): Boolean = type == TYPE_TAB_STACK

    fun isContainerType(type: String): Boolean = isSplitterType(type) || isTabStackType(type)

    fun isLocked(node: FylWidgetNode): Boolean =
        node.properties[KEY_LOCKED]?.toBooleanStrictOrNull() ?: false

    fun withLocked(node: FylWidgetNode, locked: Boolean): FylWidgetNode =
        node.copy(properties = node.properties + (KEY_LOCKED to locked.toString()))

    /**
     * Flattens a layout tree into its leaf (displayable content) widgets in visual order.
     */
    fun flattenLeafWidgets(node: FylWidgetNode): List<FylWidgetNode> {
        if (!isContainerType(node.type) && node.children.isEmpty()) {
            return listOf(node)
        }
        return node.children.flatMap { flattenLeafWidgets(it) }
    }

    private fun buildDefaultState(node: FylWidgetNode): String {
        if (node.children.isEmpty()) return ""
        return if (isSplitterType(node.type)) {
            "weights=" + node.children.joinToString(",") { "%.2f".format(java.util.Locale.US, it.weight) }
        } else {
            "activeTab=0"
        }
    }

    private fun extractWeightFallback(state: String?): Float? {
        if (state.isNullOrBlank()) return null
        val match = Regex("weight=([0-9.]+)").find(state) ?: return null
        return match.groupValues[1].toFloatOrNull()
    }

    private fun encodeSmartPrimitive(raw: String): JsonElement = when {
        raw.equals("true", ignoreCase = true) -> JsonPrimitive(true)
        raw.equals("false", ignoreCase = true) -> JsonPrimitive(false)
        raw.toIntOrNull() != null && !raw.startsWith("0") -> JsonPrimitive(raw.toInt())
        raw.startsWith("[") || raw.startsWith("{") -> runCatching {
            compactJson.parseToJsonElement(raw)
        }.getOrElse { JsonPrimitive(raw) }
        else -> JsonPrimitive(raw)
    }

    private fun primitiveOrRaw(element: JsonElement): String = when (element) {
        is JsonPrimitive -> element.contentOrNull ?: ""
        is JsonNull -> ""
        else -> compactJson.encodeToString(JsonElement.serializer(), element)
    }

    private val RESERVED_KEYS = setOf(
        KEY_ID,
        KEY_TITLE,
        KEY_LOCKED,
        KEY_STATE,
        KEY_WEIGHT,
        KEY_MIN_SIZE_DP,
        KEY_ORIENTATION,
        KEY_WIDGETS,
    )
}
