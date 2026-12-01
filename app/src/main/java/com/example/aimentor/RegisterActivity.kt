package com.example.aimentor

import android.content.Intent
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.aimentor.repositories.UserRepository
import com.example.aimentor.utils.SecurityHelper

class RegisterActivity : AppCompatActivity() {
    private lateinit var tvLogin: TextView
    private lateinit var btnRegister: Button
    private lateinit var btnCancel: Button
    private lateinit var edtUsername: EditText
    private lateinit var edtPassword: EditText
    private lateinit var edtEmail: EditText
    private lateinit var edtPhone: EditText
    private lateinit var spnEducationLevel: Spinner
    private lateinit var spnPreferredStyle: Spinner
    private lateinit var cbSubjMath: CheckBox
    private lateinit var cbSubjScience: CheckBox
    private lateinit var cbSubjProg: CheckBox
    private lateinit var cbSubjHistory: CheckBox
    private lateinit var cbSubjLang: CheckBox
    private lateinit var userRepository: UserRepository

    private val educationLevels = arrayOf("Middle School", "High School", "University")
    private val explanationStyles = arrayOf("Step-by-step", "Detailed", "Short")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_register)
        tvLogin = findViewById(R.id.tvLogin)
        btnRegister = findViewById(R.id.btnSubmit)
        btnCancel = findViewById(R.id.btnCancel)
        edtUsername = findViewById(R.id.edtUsername)
        edtPassword = findViewById(R.id.edtPassword)
        edtEmail = findViewById(R.id.edtEmail)
        edtPhone = findViewById(R.id.edtPhone)
        spnEducationLevel = findViewById(R.id.spnEducationLevel)
        spnPreferredStyle = findViewById(R.id.spnPreferredStyle)
        cbSubjMath = findViewById(R.id.cbSubjMath)
        cbSubjScience = findViewById(R.id.cbSubjScience)
        cbSubjProg = findViewById(R.id.cbSubjProg)
        cbSubjHistory = findViewById(R.id.cbSubjHistory)
        cbSubjLang = findViewById(R.id.cbSubjLang)
        userRepository = UserRepository(this)

        spnEducationLevel.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            educationLevels
        )
        spnEducationLevel.setSelection(1) // Default: High School

        spnPreferredStyle.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            explanationStyles
        )
        spnPreferredStyle.setSelection(0) // Default: Step-by-step

        btnCancel.setOnClickListener {
            edtUsername.text.clear()
            edtPassword.text.clear()
            edtEmail.text.clear()
            edtPhone.text.clear()
            spnEducationLevel.setSelection(1)
            spnPreferredStyle.setSelection(0)
            edtUsername.requestFocus()
        }

        btnRegister.setOnClickListener {
            val username = edtUsername.text.toString().trim()
            val password = edtPassword.text.toString().trim()
            val email = edtEmail.text.toString().trim()
            val phone = edtPhone.text.toString().trim()
            val selectedEduLevel = spnEducationLevel.selectedItem.toString()
            val selectedStyle = spnPreferredStyle.selectedItem.toString()

            if (username.isEmpty()) {
                edtUsername.error = "Username is required"
                return@setOnClickListener
            }
            if (password.isEmpty()) {
                edtPassword.error = "Password is required"
                return@setOnClickListener
            }
            // Security System Use Case: Password Strength Validation
            val (isStrong, pwdMsg) = SecurityHelper.validatePasswordStrength(password)
            if (!isStrong) {
                edtPassword.error = pwdMsg
                edtPassword.requestFocus()
                return@setOnClickListener
            }
            if (email.isEmpty()) {
                edtEmail.error = "Email is required"
                return@setOnClickListener
            }
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                edtEmail.error = "Email invalid format"
                return@setOnClickListener
            }
            if (userRepository.checkUserExist(username)) {
                edtUsername.error = "Username existed, please choose other !"
                return@setOnClickListener
            }
            if (userRepository.checkEmailExist(email)) {
                edtEmail.error = "Email existed, please choose other !"
                return@setOnClickListener
            }
            val selectedSubjects = mutableListOf<String>()
            if (cbSubjMath.isChecked) selectedSubjects.add("Mathematics")
            if (cbSubjScience.isChecked) selectedSubjects.add("Science")
            if (cbSubjProg.isChecked) selectedSubjects.add("Programming")
            if (cbSubjHistory.isChecked) selectedSubjects.add("History")
            if (cbSubjLang.isChecked) selectedSubjects.add("Languages")
            if (selectedSubjects.isEmpty()) {
                Toast.makeText(this, "Please select at least one subject of interest", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val subjectsString = selectedSubjects.joinToString(", ")

            val insert = userRepository.addUser(
                username = username,
                password = password,
                email = email,
                phone = phone,
                educationLevel = selectedEduLevel,
                preferredStyle = selectedStyle,
                subjectsOfInterest = subjectsString
            )
            if (insert) {
                Toast.makeText(
                    this,
                    "Register successful ($selectedEduLevel • $selectedStyle)",
                    Toast.LENGTH_SHORT
                ).show()
                val login = Intent(this, LoginActivity::class.java)
                startActivity(login)
                finish()
            } else {
                Toast.makeText(this, "Register fail, please try again", Toast.LENGTH_SHORT).show()
            }
        }

        tvLogin.setOnClickListener {
            val intentLogin = Intent(this, LoginActivity::class.java)
            startActivity(intentLogin)
            finish()
        }
    }
}