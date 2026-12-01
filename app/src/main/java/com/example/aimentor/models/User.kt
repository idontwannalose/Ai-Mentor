package com.example.aimentor.models

data class User(
    val id: Int,
    val username: String,
    val password: String,
    val email: String,
    val phone: String,
    val role: Int = 1,
    val statusUser: Int = 1,
    val educationLevel: String = "High School",
    val preferredExplanationStyle: String = "Step-by-step",
    val subjectsOfInterest: String = "Mathematics, Science",
    val twoFactorPinHash: String = "",
    val xp: Int = 0,
    val level: Int = 1,
    val badges: String = "Newcomer",
    val timeSpentMinutes: Double = 0.0,
    val createdAt: String = "",
    val updatedAt: String = ""
) {
    val studentID: String
        get() = "STU-$id"

    val passwordHash: String
        get() = password

    val hasTwoFactorEnabled: Boolean
        get() = twoFactorPinHash.isNotBlank()

    fun badgeList(): List<String> =
        badges.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    fun interestSubjectList(): List<String> =
        subjectsOfInterest.split(",").map { it.trim() }.filter { it.isNotEmpty() }
}

typealias Student = User
