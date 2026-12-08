package com.minimal.focusphone

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

class BlockedActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                goHome()
            }
        })

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            setPadding(64, 64, 64, 64)
        }

        val titleText = TextView(this).apply {
            text = "FOCUS MODE"
            setTextColor(Color.WHITE)
            textSize = 26f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.15f
            gravity = Gravity.CENTER
        }

        val subText = TextView(this).apply {
            text = "This app is blocked right now.\nStay present."
            setTextColor(Color.parseColor("#888888"))
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, 32, 0, 72)
        }

        val homeButton = Button(this).apply {
            text = "RETURN HOME"
            setTextColor(Color.BLACK)
            setBackgroundColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(64, 32, 64, 32)
            setOnClickListener { goHome() }
        }

        root.addView(titleText)
        root.addView(subText)
        root.addView(homeButton)

        setContentView(root)
    }

    private fun goHome() {
        val targetIntent = if (Prefs.isFocusMode(this)) {
            Intent(this, MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
        } else {
            Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        }
        startActivity(targetIntent)
        finish()
    }
}
