package com.kitchino.app.employee.domain

object EmployeeNameValidator {
    private const val MIN_LENGTH = 2
    private const val MAX_LENGTH = 40
    private val ALLOWED = Regex("^\\p{L}[\\p{L} \\-]*$")

    fun normalize(raw: String): String = raw.trim().replace(Regex("\\s+"), " ")

    fun validate(raw: String): String? {
        val name = normalize(raw)
        return when {
            name.isEmpty() -> "Введите имя"
            name.length < MIN_LENGTH -> "Имя слишком короткое (минимум $MIN_LENGTH символа)"
            name.length > MAX_LENGTH -> "Имя слишком длинное (максимум $MAX_LENGTH символов)"
            !ALLOWED.matches(name) ->
                "Имя может содержать буквы, пробел и дефис и начинаться с буквы"
            else -> null
        }
    }
}