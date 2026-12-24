package com.example.pay_app

import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

object NetworkClient {

    // 기본 값은 대충 하나 넣어둠 (입력 안 하고 쓰면 이걸로 감)
    @Volatile
    private var baseUrl: String = "https://192.168.37.200:443/"

    @Volatile
    private var retrofit: Retrofit? = null

    // self-signed 인증서 허용 (캡스톤용)
    private fun getUnsafeOkHttpClient(): OkHttpClient {
        val trustAllCerts = arrayOf<TrustManager>(
            object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
            }
        )

        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, trustAllCerts, SecureRandom())
        }
        val sslSocketFactory = sslContext.socketFactory
        val allHostsValid = HostnameVerifier { _, _ -> true }

        return OkHttpClient.Builder()
            .sslSocketFactory(sslSocketFactory, trustAllCerts[0] as X509TrustManager)
            .hostnameVerifier(allHostsValid)
            .build()
    }

    // ✅ 로그인 화면에서 IP를 입력하면 여기로 반영
    @Synchronized
    fun updateBaseUrl(ip: String) {
        baseUrl = "https://$ip:443/"
        retrofit = null            // 다음에 다시 만들도록 초기화
    }

    private fun getRetrofit(): Retrofit {
        val cached = retrofit
        if (cached != null) return cached

        val newRetrofit = Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(getUnsafeOkHttpClient())
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        retrofit = newRetrofit
        return newRetrofit
    }

    val api: ApiService
        get() = getRetrofit().create(ApiService::class.java)
}
