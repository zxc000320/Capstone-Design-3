package com.example.pay_app

import android.content.Intent
import android.os.Bundle
import android.widget.ImageButton
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.Snackbar
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class HomeActivity : AppCompatActivity() {

    // 로그인에서 넘겨받은 값들
    private lateinit var userId: String
    private lateinit var serverIp: String
    private var currentBalance: Int = 0

    // 화면 위젯들
    private lateinit var tvBalance: TextView
    private lateinit var btnRefresh: ImageButton
    private lateinit var btnQrRequest: MaterialButton
    private lateinit var btnSend: MaterialButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        // 1) LoginActivity 에서 받은 값
        userId = intent.getStringExtra("USER_ID") ?: ""
        currentBalance = intent.getIntExtra("BALANCE", 0)
        serverIp = intent.getStringExtra("SERVER_IP") ?: "192.168.35.213"

        // 2) 이 IP 기반으로 Retrofit 재설정
        NetworkClient.updateBaseUrl(serverIp)

        // 3) XML 과 id 연결
        tvBalance    = findViewById(R.id.tvBalance)
        btnRefresh   = findViewById(R.id.btnRefreshBalance)
        btnQrRequest = findViewById(R.id.btnQrRequest)
        btnSend      = findViewById(R.id.btnSend)

        // 4) 처음 들어왔을 때 잔액 표시
        tvBalance.text = "₩" + String.format("%,d", currentBalance)

        // 5) 버튼 동작

        // 잔액 새로고침
        btnRefresh.setOnClickListener {
            refreshBalance()
        }

        // 송금 요청(QR) 화면으로 이동
        btnQrRequest.setOnClickListener {
            val intent = Intent(this, SendByQrActivity::class.java)
            intent.putExtra("USER_ID", userId)
            intent.putExtra("SERVER_IP", serverIp)
            startActivity(intent)
        }

        // 송금하기 화면으로 이동
        btnSend.setOnClickListener {
            val intent = Intent(this, SendRequestActivity::class.java)
            intent.putExtra("USER_ID", userId)
            intent.putExtra("BALANCE", currentBalance)
            intent.putExtra("SERVER_IP", serverIp)
            startActivity(intent)
        }
    }

    /**
     * 잔액 새로고침
     */
    private fun refreshBalance() {
        Snackbar.make(
            findViewById(android.R.id.content),
            "잔액 새로고침 중...",
            Snackbar.LENGTH_SHORT
        ).show()

        val req = BalanceRequest(username = userId)

        NetworkClient.api.getBalance(req).enqueue(object : Callback<BalanceResponse> {
            override fun onResponse(
                call: Call<BalanceResponse>,
                response: Response<BalanceResponse>
            ) {
                val body = response.body()
                if (response.isSuccessful && body?.success == true && body.balance != null) {
                    currentBalance = body.balance
                    tvBalance.text = "₩" + String.format("%,d", currentBalance)

                    Snackbar.make(
                        findViewById(android.R.id.content),
                        "잔액이 갱신되었습니다.",
                        Snackbar.LENGTH_SHORT
                    ).show()
                } else {
                    Snackbar.make(
                        findViewById(android.R.id.content),
                        "잔액을 불러오지 못했습니다.",
                        Snackbar.LENGTH_SHORT
                    ).show()
                }
            }

            override fun onFailure(call: Call<BalanceResponse>, t: Throwable) {
                Snackbar.make(
                    findViewById(android.R.id.content),
                    "잔액 조회 실패: ${t.message}",
                    Snackbar.LENGTH_LONG
                ).show()
            }
        })
    }
}
