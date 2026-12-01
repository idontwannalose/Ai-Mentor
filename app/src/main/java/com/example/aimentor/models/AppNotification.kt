package com.example.aimentor.models

/**
 * Domain model representing an in-app and OS study notification.
 */
data class AppNotification(
    val id: Int = 0,
    val userId: Int,
    val message: String,
    val type: String = "Reminder", // Reminder, Motivation, Warning, Summary
    val isRead: Boolean = false,
    val createdAt: String = ""
) {
    val notificationID: String
        get() = "NOTIF-$id"

    // Phuong thuc sendNotification() / format theo Table 28
    fun sendNotification(): String = "[$type] $message"
}
