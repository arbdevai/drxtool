package com.arbdevai.drxtool.adb

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import java.security.KeyPair
import java.security.PrivateKey
import java.security.cert.Certificate
import java.util.concurrent.TimeUnit

/** AdbConnectionManager milik DrxTool: kunci privat + sertifikat diambil dari
 *  [AdbKeyStore] (file privat di filesDir, tidak pernah dikirim keluar).
 *
 *  Kunci di-cache di memori tapi cache di-invalidasi oleh [resetKeys], jadi
 *  "Reset Kunci" benar-benar merotasi kunci dalam sesi yang sama — bukan
 *  hanya menghapus file di disk sementara lazy val lama tetap dipakai. */
class DrxAdbConnectionManager(context: Context) : AbsAdbConnectionManager() {
    private val appContext = context.applicationContext

    @Volatile
    private var keyPair: KeyPair? = null

    @Volatile
    private var cachedCertificate: Certificate? = null

    init {
        setApi(Build.VERSION.SDK_INT)
        setHostAddress("127.0.0.1")
        setTimeout(15, TimeUnit.SECONDS)
    }

    private fun getKeyPair(): KeyPair = keyPair ?: synchronized(this) {
        keyPair ?: AdbKeyStore.getOrCreate(appContext).also { keyPair = it }
    }

    private fun getCachedCertificate(): Certificate = cachedCertificate ?: synchronized(this) {
        cachedCertificate ?: AdbKeyStore.getCertificate(appContext).also { cachedCertificate = it }
    }

    override fun getPrivateKey(): PrivateKey = getKeyPair().private

    override fun getCertificate(): Certificate = getCachedCertificate()

    override fun getDeviceName(): String = "DrxTool"

    /** Hapus kunci dari disk DAN dari cache memori — pairing berikutnya
     *  menghasilkan keypair baru yang belum pernah diotorisasi. */
    fun resetKeys() {
        synchronized(this) {
            keyPair = null
            cachedCertificate = null
        }
        AdbKeyStore.reset(appContext)
    }
}
