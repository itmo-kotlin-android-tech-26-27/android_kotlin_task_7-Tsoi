package com.example.task_3.domain

enum class UserRole {
    ADMIN,
    COACH,
}

data class SportsUser(
    val id: Long,
    val name: String,
    val role: UserRole,
    val login: String = "",
    val achievements: String = "",
    val photoName: String? = null,
    val reminderHours: Int? = null,
) {
    val isAdmin: Boolean
        get() = role == UserRole.ADMIN
}

enum class Rule {
    ACCESS_DENIED,
    INVALID_NAME,
    INVALID_DATE,
    INVALID_TIME,
    SCHEDULE_EXISTS,
    EMPTY_ROSTER,
    STALE_DATA,
    INVALID_LOGIN,
    INVALID_PASSWORD,
    LOGIN_TAKEN,
    BAD_CREDENTIALS,
    COACH_NOT_ASSIGNED,
    ASSIGNMENT_IN_USE,
}

class RuleViolation(val rule: Rule) : IllegalArgumentException(rule.name)

internal fun validatedName(value: String): String =
    value.trim().also {
        if (it.isBlank() || it.length > MAX_NAME_LENGTH) throw RuleViolation(Rule.INVALID_NAME)
    }

const val MAX_ACHIEVEMENTS = 1000
const val MAX_NAME_LENGTH = 100
const val MIN_PASSWORD_LENGTH = 3
const val MAX_PASSWORD_LENGTH = 128
const val MAX_LOGIN_LENGTH = 32
const val MIN_LOGIN_LENGTH = 3

internal fun validatedLogin(value: String): String =
    value.trim().lowercase(java.util.Locale.ROOT).also {
        if (!it.matches(Regex("[a-z0-9._-]{$MIN_LOGIN_LENGTH,$MAX_LOGIN_LENGTH}")))
            throw RuleViolation(Rule.INVALID_LOGIN)
    }

internal fun validatePassword(value: String) {
    if (value.isBlank() || value.length !in MIN_PASSWORD_LENGTH..MAX_PASSWORD_LENGTH)
        throw RuleViolation(Rule.INVALID_PASSWORD)
}
