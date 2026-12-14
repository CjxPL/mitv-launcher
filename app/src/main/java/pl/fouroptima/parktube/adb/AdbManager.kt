package pl.fouroptima.parktube.adb

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.AdbStream
import io.github.muntashirakon.adb.LocalServices
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Security
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.concurrent.TimeUnit

/**
 * Łączy ParkTube z lokalnym demonem ADB telefonu przez debugowanie bezprzewodowe.
 * Dzięki temu aplikacja może wykonywać polecenia powłoki (uid 2000) — to zastępuje
 * Shizuku. Klucz i certyfikat tworzymy raz i trzymamy w prywatnym katalogu aplikacji;
 * telefon zapamiętuje je po pierwszym parowaniu, więc kolejne połączenia są automatyczne.
 *
 * Wszystkie połączenia idą tylko do samego telefonu (localhost / sieć lokalna).
 */
class AdbManager private constructor(context: Context) : AbsAdbConnectionManager() {

    private val privateKey: PrivateKey
    private val cert: Certificate
    private val deviceName = "ParkTube"

    init {
        setApi(Build.VERSION.SDK_INT)
        val keyFile = File(context.filesDir, "adb_private.key")
        val certFile = File(context.filesDir, "adb_cert.pem")
        if (keyFile.exists() && certFile.exists()) {
            privateKey = KeyFactory.getInstance("RSA")
                .generatePrivate(PKCS8EncodedKeySpec(keyFile.readBytes()))
            cert = CertificateFactory.getInstance("X.509")
                .generateCertificate(certFile.inputStream())
        } else {
            val pair = KeyPairGenerator.getInstance("RSA").apply {
                initialize(2048, SecureRandom.getInstance("SHA1PRNG"))
            }.generateKeyPair()
            privateKey = pair.private
            cert = selfSignedCert(pair.public, privateKey)
            keyFile.writeBytes(privateKey.encoded)
            certFile.outputStream().use { out ->
                out.write("-----BEGIN CERTIFICATE-----\n".toByteArray())
                out.write(android.util.Base64.encode((cert as X509Certificate).encoded, android.util.Base64.DEFAULT))
                out.write("-----END CERTIFICATE-----\n".toByteArray())
            }
        }
    }

    override fun getPrivateKey(): PrivateKey = privateKey
    override fun getCertificate(): Certificate = cert
    override fun getDeviceName(): String = deviceName

    private fun selfSignedCert(publicKey: java.security.PublicKey, signingKey: PrivateKey): X509Certificate {
        val now = System.currentTimeMillis()
        val name = X500Name("CN=ParkTube")
        val builder = JcaX509v3CertificateBuilder(
            name,
            BigInteger.valueOf(now),
            Date(now),
            Date(now + 10L * 365 * 24 * 60 * 60 * 1000),
            name,
            SubjectPublicKeyInfo.getInstance(publicKey.encoded),
        )
        val signer = JcaContentSignerBuilder("SHA512withRSA").build(signingKey)
        // Własna instancja BouncyCastle, a nie nazwa „BC”: w Androidzie nazwa „BC” może wskazywać
        // systemową, okrojoną wersję bez fabryki certyfikatów X.509 („X.509 not found”).
        return JcaX509CertificateConverter().setProvider(BouncyCastleProvider())
            .getCertificate(builder.build(signer))
    }

    /**
     * Wykonuje jedno polecenie powłoki i zwraca jego wyjście.
     * Wymaga wcześniejszego połączenia (pair + autoConnect).
     */
    fun runCommand(command: String): String {
        val stream: AdbStream = openStream(LocalServices.SHELL)
        return try {
            stream.openOutputStream().use { out ->
                out.write((command + "\nexit\n").toByteArray())
                out.flush()
            }
            stream.openInputStream().readBytes().toString(Charsets.UTF_8)
        } finally {
            try {
                stream.close()
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        @Volatile
        private var instance: AdbManager? = null

        fun get(context: Context): AdbManager {
            if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
                Security.addProvider(BouncyCastleProvider())
            }
            return instance ?: synchronized(this) {
                instance ?: AdbManager(context.applicationContext).also {
                    it.setTimeout(10, TimeUnit.SECONDS)
                    instance = it
                }
            }
        }
    }
}
