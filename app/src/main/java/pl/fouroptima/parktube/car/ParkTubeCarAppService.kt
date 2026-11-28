package pl.fouroptima.parktube.car

import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator

/** Punkt wejścia dla Android Auto. */
class ParkTubeCarAppService : CarAppService() {

    override fun createHostValidator(): HostValidator {
        val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        return if (debuggable) {
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        } else {
            HostValidator.Builder(applicationContext)
                .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
                .build()
        }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onCreateSession(): Session = ParkTubeSession()
}

class ParkTubeSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen = PlayerScreen(carContext)
}
