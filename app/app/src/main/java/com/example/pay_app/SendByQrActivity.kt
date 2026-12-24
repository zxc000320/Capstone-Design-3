package com.example.pay_app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.material.snackbar.Snackbar
import com.google.zxing.integration.android.IntentIntegrator
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class SendByQrActivity : AppCompatActivity() {

    private val CAMERA_REQUEST_CODE = 1001

    // 보내는 사람 (로그인한 나)
    private var fromUser: String = ""

    // 받는 사람 (QR을 만든 사람)
    private var toUser: String = ""
    private var amount: Int = 0
    private var paymentCode: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Snackbar를 띄우기 위해 뭔가 루트 레이아웃 하나는 필요해서 임시로 사용
        // 필요하면 별도 layout (activity_send_by_qr.xml 등) 만들어서 교체해도 됨
        setContentView(R.layout.activity_home)

        // 로그인 시 HomeActivity 같은 곳에서 넘겨준 USER_ID
        fromUser = intent.getStringExtra("USER_ID") ?: ""

        checkCameraPermissionAndScan()
    }

    private fun checkCameraPermissionAndScan() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (!granted) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.CAMERA),
                CAMERA_REQUEST_CODE
            )
        } else {
            startQrScan()
        }
    }

    private fun startQrScan() {
        val integrator = IntentIntegrator(this)
        integrator.setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)
        integrator.setPrompt("송금 대상의 QR을 스캔하세요")
        integrator.setBeepEnabled(true)
        integrator.initiateScan()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        if (requestCode == CAMERA_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startQrScan()
            } else {
                Snackbar.make(
                    findViewById(android.R.id.content),
                    "카메라 권한이 필요합니다.",
                    Snackbar.LENGTH_LONG
                ).show()
                finish()
            }
        } else {
            super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val result = IntentIntegrator.parseActivityResult(requestCode, resultCode, data)
        if (result != null) {
            if (result.contents == null) {
                Snackbar.make(
                    findViewById(android.R.id.content),
                    "스캔이 취소되었습니다.",
                    Snackbar.LENGTH_SHORT
                ).show()
                finish()
            } else {
                try {
                    // QR 안에는 QrDisplayActivity에서 만든 JSON이 들어있다고 가정:
                    // { "user": "...", "amount": 1000, "paymentCode": "..." }
                    val obj = JSONObject(result.contents)

                    toUser = obj.getString("user")
                    amount = obj.getInt("amount")
                    paymentCode = obj.getString("paymentCode")

                    showConfirmDialog()
                } catch (e: Exception) {
                    Snackbar.make(
                        findViewById(android.R.id.content),
                        "QR 형식이 올바르지 않습니다.\n(user, amount, paymentCode 필요)",
                        Snackbar.LENGTH_LONG
                    ).show()
                    finish()
                }
            }
        } else {
            super.onActivityResult(requestCode, resultCode, data)
        }
    }

    private fun showConfirmDialog() {
        AlertDialog.Builder(this)
            .setTitle("송금 확인")
            .setMessage("QR에 포함된 사용자 '$toUser'에게\n${amount}원을 송금하시겠습니까?")
            .setPositiveButton("네") { _, _ ->
                showSecondPasswordDialog()
            }
            .setNegativeButton("아니오") { _, _ ->
                finish()
            }
            .show()
    }

    private fun showSecondPasswordDialog() {
        val et = EditText(this).apply {
            hint = "2차 비밀번호"
            inputType = InputType.TYPE_CLASS_NUMBER or
                    InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }

        AlertDialog.Builder(this)
            .setTitle("2차 비밀번호 입력")
            .setView(et)
            .setPositiveButton("확인") { _, _ ->
                val secondPw = et.text.toString().trim()
                if (secondPw.isEmpty()) {
                    Snackbar.make(
                        findViewById(android.R.id.content),
                        "2차 비밀번호를 입력하세요.",
                        Snackbar.LENGTH_SHORT
                    ).show()
                } else {
                    sendTransfer(secondPw)
                }
            }
            .setNegativeButton("취소") { _, _ ->
                finish()
            }
            .show()
    }

    private fun sendTransfer(secondPw: String) {
        val req = TransferRequest(
            fromUser = fromUser,
            toUser = toUser,
            amount = amount,
            paymentCode = paymentCode,
            secondPassword = secondPw
        )

        NetworkClient.api.transfer(req)
            .enqueue(object : Callback<TransferResponse> {
                override fun onResponse(
                    call: Call<TransferResponse>,
                    response: Response<TransferResponse>
                ) {
                    val body = response.body()

                    if (response.isSuccessful && body?.success == true) {
                        Snackbar.make(
                            findViewById(android.R.id.content),
                            "송금이 완료되었습니다.",
                            Snackbar.LENGTH_LONG
                        ).show()
                        // 필요하면 여기서 HomeActivity 로 돌아가서 잔액 갱신
                        finish()
                    } else {
                        Snackbar.make(
                            findViewById(android.R.id.content),
                            "송금 실패: ${body?.message ?: "서버 오류"}",
                            Snackbar.LENGTH_LONG
                        ).show()
                    }
                }

                override fun onFailure(call: Call<TransferResponse>, t: Throwable) {
                    Snackbar.make(
                        findViewById(android.R.id.content),
                        "서버 오류: ${t.message}",
                        Snackbar.LENGTH_LONG
                    ).show()
                }
            })
    }
}
