package com.example.aimentor

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.aimentor.repositories.UserRepository
import com.example.aimentor.utils.SecurityHelper
import com.example.aimentor.utils.SessionManager

class AccountManagementActivity : AppCompatActivity() {

    private lateinit var sessionManager: SessionManager
    private lateinit var userRepository: UserRepository

    private lateinit var btnBackAccount: ImageButton
    private lateinit var tvAccStudentId: TextView
    private lateinit var tvAccStatusBadge: TextView
    private lateinit var tvAccUsername: TextView
    private lateinit var tvAccEmail: TextView
    private lateinit var tvAccPhone: TextView
    private lateinit var tvAccEduLevel: TextView
    private lateinit var tvAccCreatedAt: TextView

    private lateinit var edtCurrentPassword: EditText
    private lateinit var edtNewPassword: EditText
    private lateinit var edtConfirmPassword: EditText
    private lateinit var btnUpdatePassword: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_account_management)

        sessionManager = SessionManager(this)
        userRepository = UserRepository(this)

        bindViews()
        loadAccountInfo()
        setupChangePassword()
    }

    private fun bindViews() {
        btnBackAccount = findViewById(R.id.btnBackAccount)
        tvAccStudentId = findViewById(R.id.tvAccStudentId)
        tvAccStatusBadge = findViewById(R.id.tvAccStatusBadge)
        tvAccUsername = findViewById(R.id.tvAccUsername)
        tvAccEmail = findViewById(R.id.tvAccEmail)
        tvAccPhone = findViewById(R.id.tvAccPhone)
        tvAccEduLevel = findViewById(R.id.tvAccEduLevel)
        tvAccCreatedAt = findViewById(R.id.tvAccCreatedAt)

        edtCurrentPassword = findViewById(R.id.edtCurrentPassword)
        edtNewPassword = findViewById(R.id.edtNewPassword)
        edtConfirmPassword = findViewById(R.id.edtConfirmPassword)
        btnUpdatePassword = findViewById(R.id.btnUpdatePassword)

        btnBackAccount.setOnClickListener {
            finish()
        }
    }

    private fun loadAccountInfo() {
        val uid = sessionManager.getUserId()
        if (uid == -1) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        val user = userRepository.getUserById(uid)
        if (user == null) {
            Toast.makeText(this, "Account not found", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        tvAccStudentId.text = "Student ID: ${user.studentID}"
        tvAccStatusBadge.text = if (user.statusUser == 1) "Active" else "Locked"
        tvAccUsername.text = user.username
        tvAccEmail.text = user.email
        tvAccPhone.text = user.phone.ifBlank { "Not provided" }
        tvAccEduLevel.text = "${user.educationLevel} • ${user.preferredExplanationStyle}"
        tvAccCreatedAt.text = user.createdAt.ifBlank { "-" }
    }

    private fun setupChangePassword() {
        btnUpdatePassword.setOnClickListener {
            val uid = sessionManager.getUserId()
            if (uid == -1) return@setOnClickListener

            val currentPwd = edtCurrentPassword.text.toString().trim()
            val newPwd = edtNewPassword.text.toString().trim()
            val confirmPwd = edtConfirmPassword.text.toString().trim()

            if (currentPwd.isEmpty()) {
                edtCurrentPassword.error = "Current password is required"
                edtCurrentPassword.requestFocus()
                return@setOnClickListener
            }

            if (!userRepository.verifyCurrentPassword(uid, currentPwd)) {
                edtCurrentPassword.error = "Current password is incorrect"
                edtCurrentPassword.requestFocus()
                return@setOnClickListener
            }

            if (newPwd.isEmpty()) {
                edtNewPassword.error = "New password is required"
                edtNewPassword.requestFocus()
                return@setOnClickListener
            }

            if (newPwd == currentPwd) {
                edtNewPassword.error = "New password must be different from current password"
                edtNewPassword.requestFocus()
                return@setOnClickListener
            }

            val (isStrong, strengthMsg) = SecurityHelper.validatePasswordStrength(newPwd)
            if (!isStrong) {
                edtNewPassword.error = strengthMsg
                edtNewPassword.requestFocus()
                return@setOnClickListener
            }

            if (confirmPwd != newPwd) {
                edtConfirmPassword.error = "Passwords do not match"
                edtConfirmPassword.requestFocus()
                return@setOnClickListener
            }

            val updated = userRepository.changePassword(uid, newPwd)
            if (updated) {
                edtCurrentPassword.text.clear()
                edtNewPassword.text.clear()
                edtConfirmPassword.text.clear()
                Toast.makeText(this, "Password updated successfully", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Failed to update password. Please try again.", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
