package com.example.pay_app

import android.os.Bundle
import android.widget.EditText
import com.google.android.material.button.MaterialButton
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.snackbar.Snackbar
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.content.Intent

class SendRequestActivity : AppCompatActivity() {

    private lateinit var etAmount: EditText
    private lateinit var btnRequest: MaterialButton

    private var userId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_send_request)

        // 로그인할 때 넘겨준 USER_ID 받기
        userId = intent.getStringExtra("USER_ID") ?: ""

        etAmount = findViewById(R.id.etAmount)
        btnRequest = findViewById(R.id.btnRequest)

        btnRequest.setOnClickListener {
            try {
                val amountStr = etAmount.text.toString().trim()
                if (amountStr.isEmpty()) {
                    Snackbar.make(btnRequest, "금액을 입력하세요.", Snackbar.LENGTH_SHORT).show()
                    return@setOnClickListener
                }

                val amount = amountStr.toInt()

                // 시간 문자열 (LocalDateTime 대신, 모든 버전에서 안전한 방식)
                val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault())
                val timestamp = formatter.format(Date())


                val encReq = CryptoUtils.buildEncryptedRequest(
                    context = this,
                    storeName = userId,
                    amount = amount
                )

                NetworkClient.api.sendEncrypted(encReq)
                    .enqueue(object : Callback<EncryptedResponse> {
                        override fun onResponse(
                            call: Call<EncryptedResponse>,
                            response: Response<EncryptedResponse>
                        ) {
                            val body = response.body()

                            val code = response.code()
                            val msgFromBody = body?.message
                            val rawError = try {
                                response.errorBody()?.string()
                            } catch (e: Exception) {
                                null
                            }

                            if (response.isSuccessful && body?.status == "success") {
                                // ✅ 1단계: 여기까지 들어왔는지 먼저 찍기
                                Snackbar.make(
                                    btnRequest,
                                    "✅ 성공 분기 진입: code=$code, msg=${body.message}",
                                    Snackbar.LENGTH_LONG
                                ).show()

                                val amt = body.amount?.toInt() ?: amount
                                val paymentCode = body.number ?: ""

                                // ✅ 2단계: 넘겨줄 값도 한 번 찍어보기
                                Snackbar.make(
                                    btnRequest,
                                    "다음 화면으로 전달: user=$userId, amount=$amt, code=$paymentCode",
                                    Snackbar.LENGTH_LONG
                                ).show()

                                val intent = Intent(this@SendRequestActivity, QrDisplayActivity::class.java).apply {
                                    putExtra("USERNAME", userId)
                                    putExtra("AMOUNT", amt)
                                    putExtra("PAYMENT_CODE", paymentCode)
                                }

                                // ✅ 3단계: 실제로 startActivity 전에 로그 남기기
                                Snackbar.make(
                                    btnRequest,
                                    "startActivity 호출 직전",
                                    Snackbar.LENGTH_SHORT
                                ).show()

                                startActivity(intent)

                                // ✅ 4단계: 현재 화면은 끝내버리기 (그래야 화면 전환이 확실히 보임)
                                finish()

                            } else {
                                val msg = when {
                                    !msgFromBody.isNullOrBlank() ->
                                        "요청 실패 (code=$code): $msgFromBody"
                                    !rawError.isNullOrBlank() ->
                                        "요청 실패 (code=$code): $rawError"
                                    else ->
                                        "요청 실패: 알 수 없는 오류 (code=$code)"
                                }

                                Snackbar.make(
                                    btnRequest,
                                    msg,
                                    Snackbar.LENGTH_LONG
                                ).show()
                            }
                        }
                        override fun onFailure(call: Call<EncryptedResponse>, t: Throwable) {
                            Snackbar.make(
                                btnRequest,
                                "서버 오류: ${t.message}",
                                Snackbar.LENGTH_SHORT
                            ).show()
                        }
                    })

            } catch (e: Exception) {
                Snackbar.make(
                    btnRequest,
                    "예외 발생: ${e::class.simpleName} / ${e.message}",
                    Snackbar.LENGTH_LONG
                ).show()
            }
        }
    }
}
