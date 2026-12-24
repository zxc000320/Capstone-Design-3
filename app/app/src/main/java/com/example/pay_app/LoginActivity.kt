package com.example.pay_app

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class LoginActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences

    companion object {
        private const val PREF_NAME = "login_prefs"
        private const val KEY_FAIL_COUNT = "fail_count"
        private const val KEY_BLOCKED_UNTIL = "blocked_until"

        private const val MAX_FAIL = 3                       // 최대 실패 횟수
        private const val BLOCK_DURATION_MS = 5 * 60 * 1000L // 5분
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        // 로그인 실패 횟수 / 차단시간 저장용
        prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE)

        val etId = findViewById<TextInputEditText>(R.id.etId)
        val etPw = findViewById<TextInputEditText>(R.id.etPw)
        val etServerIp = findViewById<TextInputEditText>(R.id.etServerIp)
        val btn = findViewById<MaterialButton>(R.id.btnLogin)

        btn.setOnClickListener {
            try {
                val now = System.currentTimeMillis()
                val blockedUntil = prefs.getLong(KEY_BLOCKED_UNTIL, 0L)

                // 1) 먼저 차단 상태인지 검사
                if (blockedUntil > now) {
                    val remainSec = (blockedUntil - now) / 1000
                    val remainMin = remainSec / 60
                    val remainText = if (remainMin > 0) {
                        "${remainMin}분 후 다시 시도해 주세요."
                    } else {
                        "잠시 후 다시 시도해 주세요."
                    }
                    Snackbar.make(
                        btn,
                        "로그인 실패가 반복되어 일시적으로 로그인이 제한되었습니다.\n$remainText",
                        Snackbar.LENGTH_LONG
                    ).show()
                    return@setOnClickListener
                }

                val id = etId.text?.toString()?.trim().orEmpty()
                val pw = etPw.text?.toString()?.trim().orEmpty()
                val serverIpInput = etServerIp.text?.toString()?.trim().orEmpty()

                if (serverIpInput.isEmpty()) {
                    Snackbar.make(btn, "서버 IP를 입력하세요.", Snackbar.LENGTH_SHORT).show()
                    return@setOnClickListener
                }

                if (id.isEmpty() || pw.isEmpty()) {
                    Snackbar.make(btn, "아이디와 비밀번호를 입력하세요.", Snackbar.LENGTH_SHORT).show()
                    return@setOnClickListener
                }

                // ✅ 입력한 IP로 서버 주소 설정
                NetworkClient.updateBaseUrl(serverIpInput)

                Snackbar.make(btn, "서버 요청 시작 (IP: $serverIpInput)", Snackbar.LENGTH_SHORT).show()

                val request = LoginRequest(username = id, password = pw)

                NetworkClient.api.login(request).enqueue(object : Callback<LoginResponse> {
                    override fun onResponse(
                        call: Call<LoginResponse>,
                        response: Response<LoginResponse>
                    ) {
                        val body = response.body()

                        Snackbar.make(
                            btn,
                            "응답: status=${body?.status}, message=${body?.message}",
                            Snackbar.LENGTH_SHORT
                        ).show()

                        if (response.isSuccessful && body?.status == "success") {
                            // ✅ 로그인 성공 → 실패 기록 초기화
                            clearFailState()

                            Snackbar.make(btn, "로그인 성공, 화면 이동", Snackbar.LENGTH_SHORT)
                                .show()

                            val intent = Intent(this@LoginActivity, HomeActivity::class.java)

                            intent.putExtra("USER_ID", body.username ?: id)

                            val balanceInt = body.balance?.toIntOrNull() ?: 0
                            intent.putExtra("BALANCE", balanceInt)

                            // 필요하면 서버 IP도 넘겨 둘 수 있음
                            intent.putExtra("SERVER_IP", serverIpInput)

                            intent.putExtra("TOKEN", "")

                            startActivity(intent)
                            finish()
                        } else {
                            // ❌ 로그인 실패 → 실패 카운트 증가 & 필요하면 차단
                            val msg = body?.message ?: "아이디/비밀번호를 확인하세요."
                            Snackbar.make(btn, msg, Snackbar.LENGTH_SHORT).show()
                            handleLoginFail(btn)
                        }
                    }

                    override fun onFailure(call: Call<LoginResponse>, t: Throwable) {
                        // 네트워크 오류는 "비밀번호 틀림"이 아니므로 실패 카운트는 올리지 않음
                        Snackbar.make(
                            btn,
                            "onFailure: ${t.message}",
                            Snackbar.LENGTH_LONG
                        ).show()
                    }
                })
            } catch (e: Exception) {
                Snackbar.make(
                    btn,
                    "예외 발생: ${e::class.simpleName} / ${e.message}",
                    Snackbar.LENGTH_LONG
                ).show()
                // 이 경우도 "비밀번호 틀림" 상황은 아니라서 카운트는 안 올림
            }
        }
    }

    // 실패 처리 로직: 3번 이상이면 5분 차단
    private fun handleLoginFail(btn: MaterialButton) {
        val now = System.currentTimeMillis()
        var failCount = prefs.getInt(KEY_FAIL_COUNT, 0)
        failCount += 1

        if (failCount >= MAX_FAIL) {
            val blockedUntil = now + BLOCK_DURATION_MS
            prefs.edit()
                .putInt(KEY_FAIL_COUNT, 0)          // 카운트 초기화
                .putLong(KEY_BLOCKED_UNTIL, blockedUntil)
                .apply()

            Snackbar.make(
                btn,
                "아이디/비밀번호를 여러 번 잘못 입력하여\n5분 동안 로그인이 제한됩니다.",
                Snackbar.LENGTH_LONG
            ).show()
        } else {
            prefs.edit()
                .putInt(KEY_FAIL_COUNT, failCount)
                .apply()

            Snackbar.make(
                btn,
                "아이디/비밀번호를 확인하세요. (${failCount}/${MAX_FAIL})",
                Snackbar.LENGTH_SHORT
            ).show()
        }
    }

    // 로그인 성공 시 실패 상태 초기화
    private fun clearFailState() {
        prefs.edit()
            .putInt(KEY_FAIL_COUNT, 0)
            .putLong(KEY_BLOCKED_UNTIL, 0L)
            .apply()
    }
}
