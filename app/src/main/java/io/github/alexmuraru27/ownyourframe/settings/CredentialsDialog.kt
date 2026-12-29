package io.github.alexmuraru27.ownyourframe.settings

import android.app.Activity
import android.app.AlertDialog
import android.text.InputType
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import io.github.alexmuraru27.ownyourframe.OwnYourFrameApp
import io.github.alexmuraru27.ownyourframe.R
import io.github.alexmuraru27.ownyourframe.web.CredentialStore

/**
 * Sets, changes or resets the web username and password. The old password is never required:
 * physical access to the frame is what authorizes a reset.
 */
class CredentialsDialog(
    private val activity: Activity,
    private val currentUsername: String?,
    private val onSaved: () -> Unit
)
{
    fun show()
    {
        val view = activity.layoutInflater.inflate(R.layout.dialog_credentials, null)
        val username = view.findViewById<EditText>(R.id.credentials_username)
        val password = view.findViewById<EditText>(R.id.credentials_password)
        val confirm = view.findViewById<EditText>(R.id.credentials_confirm)
        val showPassword = view.findViewById<CheckBox>(R.id.credentials_show)
        val error = view.findViewById<TextView>(R.id.credentials_error)

        username.setText(currentUsername ?: "")
        showPassword.setOnCheckedChangeListener { _, checked ->
            val type = passwordInputType(checked)
            password.inputType = type
            confirm.inputType = type
            password.setSelection(password.text.length)
            confirm.setSelection(confirm.text.length)
        }

        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.credentials_title)
            .setView(view)
            .setPositiveButton(R.string.credentials_save, null)
            .setNegativeButton(R.string.credentials_cancel, null)
            .create()

        // Replaces the default click handling so the dialog stays open while the input is invalid.
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val newUsername = username.text.toString().trim()
                val newPassword = password.text.toString()
                val problem = validate(newUsername, newPassword, confirm.text.toString())
                if (problem != null)
                {
                    error.text = problem
                    error.visibility = View.VISIBLE
                }
                else
                {
                    save(newUsername, newPassword)
                    dialog.dismiss()
                }
            }
        }
        dialog.show()
    }

    private fun validate(username: String, password: String, confirmation: String): String?
    {
        if (username.isEmpty() || username.length > CredentialStore.MAX_USERNAME_LENGTH)
        {
            return activity.getString(R.string.credentials_error_username, CredentialStore.MAX_USERNAME_LENGTH)
        }
        if (password.length < CredentialStore.MIN_PASSWORD_LENGTH)
        {
            return activity.getString(R.string.credentials_error_password, CredentialStore.MIN_PASSWORD_LENGTH)
        }
        if (password.length > CredentialStore.MAX_PASSWORD_LENGTH)
        {
            return activity.getString(R.string.credentials_error_password_long, CredentialStore.MAX_PASSWORD_LENGTH)
        }
        if (password != confirmation)
        {
            return activity.getString(R.string.credentials_error_mismatch)
        }
        return null
    }

    /** Hashing is deliberately slow, so it runs off the UI thread. */
    private fun save(username: String, password: String)
    {
        val app = OwnYourFrameApp.from(activity)
        app.io.execute {
            app.changeCredentials(username, password)
            activity.runOnUiThread { onSaved() }
        }
    }

    private fun passwordInputType(visible: Boolean): Int
    {
        if (visible)
        {
            return InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        }
        return InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
    }
}
