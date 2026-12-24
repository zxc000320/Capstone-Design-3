package com.example.pay_app

import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.POST

// ===== 예전 앱 구조용 데이터 클래스들 (로그인, 잔액, 결제요청 등) =====
// ※ 지금 서버(Qr_Server.py)는 이 API들을 지원하지 않지만,
//    HomeActivity, LoginActivity, SendRequestActivity가 이 타입들을 참조하니까
//    "컴파일 에러만 없애기" 용도로 그대로 둔다.

data class LoginRequest(
    val username: String,
    val password: String
)

data class LoginResponse(
    val status: String,       // "success" / "error"
    val message: String,      // "로그인 성공" / "비밀번호가 일치하지 않습니다." 등
    val username: String?,    // 성공 시 사용자 아이디
    val balance: String?      // CSV에서 문자열로 올 가능성 높으니 String으로 받고 나중에 Int로 변환
)

data class BalanceRequest(
    val username: String
)

data class BalanceResponse(
    val success: Boolean,
    val balance: Int?
)

data class PaymentRequest(
    val username: String,
    val amount: Int,
    val timestamp: String
)

data class PaymentResponse(
    val success: Boolean,
    val paymentCode: String?,
    val amount: Int?,
    val username: String?
)

data class TransferRequest(
    val fromUser: String,
    val toUser: String,
    val amount: Int,
    val paymentCode: String,
    val secondPassword: String
)

data class TransferResponse(
    val success: Boolean,
    val message: String?
)


// ===== 우리 새 서버(Qr_Server.py)용 암호화 요청/응답 =====

data class EncryptedRequest(
    val aes_key: String,
    val data: String,
    val hash: String,
    val hmac: String
)

data class EncryptedResponse(
    val status: String,
    val message: String,
    val storeName: String?,
    val amount: Double?,
    val number: String?
)
interface ApiService {

    // ---- 예전 앱 API (실제 서버에는 없음 / 쓰면 404 날 수 있음) ----
    @POST("/api/login")
    fun login(@Body request: LoginRequest): Call<LoginResponse>

    @POST("/api/balance")
    fun getBalance(@Body request: BalanceRequest): Call<BalanceResponse>

    @POST("/api/payment_request")
    fun paymentRequest(@Body request: PaymentRequest): Call<PaymentResponse>

    @POST("/api/transfer")
    fun transfer(@Body request: TransferRequest): Call<TransferResponse>




    // ---- 우리 보안 서버용 새 엔드포인트 ----
    @POST("/")
    fun sendEncrypted(
        @Body request: EncryptedRequest
    ): Call<EncryptedResponse>
}
