package com.arbdevai.drxtool.adb

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import java.security.PrivateKey
import java.security.cert.Certificate
import java.util.concurrent.TimeUnit

class DrxAdbConnectionManager(context: Context) : AbsAdbConnectionManager() {
    private val appContext = context.applicationContext
    private val keyPair by lazy { AdbKeyStore.getOrCreate(appContext) }
    private val cachedCertificate by lazy { AdbKeyStore.getCertificate(appContext) }

    init {
        setApi(Build.VERSION.SDK_INT)
        setHostAddress("127.0.0.1")
        setTimeout(15, TimeUnit.SECONDS)
    }

    override fun getPrivateKey(): PrivateKey = keyPair.private

    override fun getCertificate(): Certificate = cachedCertificate

    override fun getDeviceName(): String = "DrxTool"

    fun resetKeys() {
        AdbKeyStore.reset(appContext)
    }
}
