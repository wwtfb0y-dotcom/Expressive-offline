package com.expressive.keyboard

/** A deliberately small JSON subset. Only known numeric appearance fields are accepted. */
internal object ThemeFormat {
    const val LIMIT = 4096
    val fields = setOf(Option.DESIGN, Option.MODE, Option.FONT, Option.SHAPE, Option.ANIMATION,
        Option.EMOJI, Option.RADIUS, Option.COLOR, Option.BACKGROUND, Option.KEYS, Option.INK,
        Option.FUNCTION, Option.OPACITY, Option.GAP, Option.HEIGHT, Option.SIZE, Option.SPEED, Option.STRENGTH)

    fun validate(values: Map<Option, Int>) {
        require(values.keys == fields && values.all { (key, value) -> key.valid(value) })
    }

    fun encode(values: Map<Option, Int>): String {
        validate(values)
        return fields.joinToString(",\n", "{\n  \"version\": 1,\n", "\n}\n") {
            "  \"${it.name}\": ${values.getValue(it)}"
        }
    }

    private val property = Regex("""\s*"(version|[A-Z_]{1,24})"\s*:\s*(0|[1-9][0-9]{0,7})\s*""")
    fun decode(raw: String): Map<Option, Int> {
        require(raw.length <= LIMIT && raw.all { it in ' '..'~' || it in "\r\n\t" })
        val json = raw.trim()
        require(json.startsWith('{') && json.endsWith('}'))
        val values = mutableMapOf<Option, Int>()
        var version = false
        for (pair in json.drop(1).dropLast(1).split(',')) {
            val (key, number) = requireNotNull(property.matchEntire(pair)).destructured
            if (key == "version") {
                require(!version && number == "1")
                version = true
            } else {
                val field = requireNotNull(fields.find { it.name == key })
                require(values.put(field, number.toInt()) == null)
            }
        }
        require(version)
        validate(values)
        return values
    }
}
