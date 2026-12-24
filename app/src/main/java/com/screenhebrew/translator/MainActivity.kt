package com.screenhebrew.translator

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 36, 24, 24)
            layoutDirection = android.view.View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(0xFFF5F7FA.toInt())
        }
        root.addView(TextView(this).apply {
            text = "מתרגם מסך לעברית"
            textSize = 28f
            setTextColor(0xFF172554.toInt())
            gravity = Gravity.CENTER
        }, match())
        root.addView(TextView(this).apply {
            text = "תרגום טקסטים מאפליקציות אחרות לעברית, בחלונית צפה. מתאים לטלפונים ולטאבלטים עם Android 5 ומעלה."
            textSize = 17f
            setTextColor(0xFF334155.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 28)
        }, match())
        root.addView(button("1. הפעלת שירות התרגום") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }, match())
        root.addView(button("2. אישור הצגה מעל אפליקציות") {
            if (Build.VERSION.SDK_INT >= 23) {
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                startActivity(intent)
            } else {
                android.widget.Toast.makeText(this, "בגרסה זו ההרשאה מנוהלת דרך שירות הנגישות.", android.widget.Toast.LENGTH_LONG).show()
            }
        }, match())
        root.addView(button("בדיקת הגדרות נגישות") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }, match())
        root.addView(TextView(this).apply {
            text = "חשוב לדעת: Android לא מאפשר להחליף באופן גורף את כל המחרוזות המקוריות בכל אפליקציה. האפליקציה מזהה טקסטים שנגישים לשירות הנגישות ומציגה את התרגום בחלונית. טקסטים שמצוירים כתמונה או שאינם חשופים לנגישות עשויים שלא להיתרגם. לצורך התרגום הטקסט נשלח לשירות חיצוני באינטרנט; אין להשתמש במסכים עם מידע רגיש."
            textSize = 14f
            setTextColor(0xFF64748B.toInt())
            setPadding(4, 28, 4, 0)
        }, match())
        setContentView(root)
    }

    private fun match() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = 14 }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        textSize = 16f
        isAllCaps = false
        setOnClickListener { action() }
    }
}
