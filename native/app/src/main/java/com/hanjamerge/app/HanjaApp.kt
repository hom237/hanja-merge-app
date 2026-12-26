package com.hanjamerge.app

import android.app.Application
import com.hanjamerge.app.data.HanjaRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

class HanjaApp : Application() {
    val appScope = CoroutineScope(SupervisorJob())
    val repo: HanjaRepository by lazy { HanjaRepository(assets, appScope) }

    override fun onCreate() {
        super.onCreate()
        repo   // 앱이 뜨자마자 데이터 읽기 시작
    }
}
