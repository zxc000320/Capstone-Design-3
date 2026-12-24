package com.example.pay_app

import android.content.Intent
import android.os.Bundle
import android.view.animation.AnimationUtils
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import android.view.animation.Animation

class SplashActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setTheme(R.style.Theme_PayApp) // 테마 적용(필요시)
        setContentView(R.layout.activity_splash)

        val tv = findViewById<TextView>(R.id.tvWelcome)

// 1) 페이드인 먼저 실행
        val fadeIn = AnimationUtils.loadAnimation(this, R.anim.fade_in)
        val fadeOut = AnimationUtils.loadAnimation(this, R.anim.fade_out)

// 2) 페이드인 끝난 뒤에 페이드아웃 시작
        fadeIn.setAnimationListener(object : Animation.AnimationListener {
            override fun onAnimationStart(animation: Animation?) {}
            override fun onAnimationRepeat(animation: Animation?) {}
            override fun onAnimationEnd(animation: Animation?) {
                tv.startAnimation(fadeOut)
            }
        })
        tv.startAnimation(fadeIn)

// 3) 전체 2.3초 후에 다음 화면으로 이동
        tv.postDelayed({
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }, 2300)
    }
}