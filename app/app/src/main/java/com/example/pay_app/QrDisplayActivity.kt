package com.example.pay_app

import android.graphics.Bitmap
import android.os.Bundle
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONObject
import com.google.android.material.snackbar.Snackbar



class QrDisplayActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_qr_display)

        val user = intent.getStringExtra("USERNAME") ?: ""
        val amount = intent.getIntExtra("AMOUNT", 0)
        val paymentCode = intent.getStringExtra("PAYMENT_CODE") ?: ""

        // 🔍 진입 여부 + 전달값 먼저 확인
        Snackbar.make(
            findViewById(android.R.id.content),
            "QR 화면 진입: user=$user, amount=$amount, code=$paymentCode",
            Snackbar.LENGTH_LONG
        ).show()

        val qrImage = findViewById<ImageView>(R.id.qrImage)

        // QR에 넣을 JSON
        val qrJson = JSONObject().apply {
            put("user", user)
            put("amount", amount)
            put("paymentCode", paymentCode)
        }.toString()

        val size = 600

        try {
            val bitMatrix = QRCodeWriter().encode(qrJson, BarcodeFormat.QR_CODE, size, size)
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)

            for (x in 0 until size) {
                for (y in 0 until size) {
                    bmp.setPixel(
                        x,
                        y,
                        if (bitMatrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
                    )
                }
            }

            qrImage.setImageBitmap(bmp)
        } catch (e: Exception) {
            // 🔍 QR 생성 과정에서 예외 나면 여기로 옴
            Snackbar.make(
                findViewById(android.R.id.content),
                "QR 생성 오류: ${e::class.simpleName} / ${e.message}",
                Snackbar.LENGTH_LONG
            ).show()
        }
    }
}