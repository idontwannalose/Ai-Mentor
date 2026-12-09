package com.example.aimentor

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.aimentor.models.User
import com.example.aimentor.repositories.UserRepository
import com.example.aimentor.utils.SessionManager

class LoginActivity : AppCompatActivity() {
    private lateinit var userRepository: UserRepository
    private lateinit var sessionManager: SessionManager
    private var isPasswordVisible: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_linear_layout_login) // view giao dien
        val edtUser = findViewById<EditText>(R.id.edtUsername) // tim phan tu ngoai view giao dien
        val edtPassword = findViewById<EditText>(R.id.edtPassword)
        val btnTogglePassword = findViewById<ImageButton>(R.id.btnTogglePassword)
        val btnSubmit = findViewById<Button>(R.id.btnSubmit)
        val btnCancel = findViewById<Button>(R.id.btnCancel)
        val tvRegister = findViewById<TextView>(R.id.tvRegister)
        userRepository = UserRepository(this)
        sessionManager = SessionManager(this)

        btnTogglePassword.setOnClickListener {
            isPasswordVisible = !isPasswordVisible
            if (isPasswordVisible) {
                edtPassword.transformationMethod = HideReturnsTransformationMethod.getInstance()
                btnTogglePassword.setImageResource(R.drawable.ic_visibility_off)
            } else {
                edtPassword.transformationMethod = PasswordTransformationMethod.getInstance()
                btnTogglePassword.setImageResource(R.drawable.ic_visibility)
            }
            edtPassword.setSelection(edtPassword.text?.length ?: 0)
        }

        tvRegister.setOnClickListener {
            // chuyen sang man hinh dang ky tai khoan
            val intentRegister = Intent(this, RegisterActivity::class.java)
            startActivity(intentRegister)
        }

        btnCancel.setOnClickListener {
            // xoa du lieu da nhap trong form
            edtUser.text.clear()
            edtPassword.text.clear()
            edtUser.requestFocus()
        }

        btnSubmit.setOnClickListener {
            // bat su kien click vao button
            // kiem tra du lieu
            if (validateLogin(edtUser, edtPassword)) {
                val username = edtUser.text.toString().trim() // lay username
                val password = edtPassword.text.toString().trim() // lay password
                // xu ly dang nhap voi SQLite
                val user = userRepository.checkLogin(username, password)
                if (user != null) {
                    if (user.hasTwoFactorEnabled) {
                        promptTwoFactorDialog(user)
                    } else {
                        completeLoginSuccess(user)
                    }
                } else {
                    Toast.makeText(this, "Invalid username or password", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun promptTwoFactorDialog(user: User) {
        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()
        val edtOtp = EditText(this).apply {
            hint = "Enter your Security PIN"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setPadding(pad, pad, pad, pad)
        }
        AlertDialog.Builder(this)
            .setTitle("Two-Factor Verification")
            .setMessage("Please enter the Security PIN configured on your account:")
            .setView(edtOtp)
            .setPositiveButton("Verify") { _, _ ->
                val entered = edtOtp.text.toString().trim()
                if (userRepository.verifyTwoFactorPin(user, entered)) {
                    completeLoginSuccess(user)
                } else {
                    Toast.makeText(this, "Incorrect Security PIN", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun completeLoginSuccess(user: User) {
        sessionManager.saveUserSession(user)
        Toast.makeText(
            this,
            "Welcome back, ${user.username}!",
            Toast.LENGTH_SHORT
        ).show()
        val intent = Intent(this, MainActivity::class.java)
        intent.putExtra("USER_ID", user.id)
        intent.putExtra("USERNAME", user.username)
        intent.putExtra("EMAIL", user.email)
        startActivity(intent)
        finish()
    }

    private fun validateLogin(edtUsername: EditText, edtPassword: EditText): Boolean {
        val user = edtUsername.text.toString().trim()
        val pass = edtPassword.text.toString().trim()
        if (user.isBlank()) {
            edtUsername.error = "Username is required"
            edtUsername.requestFocus()
            return false
        }
        if (pass.isBlank()) {
            edtPassword.error = "Password is required"
            edtPassword.requestFocus()
            return false
        }
        return true
    }
}