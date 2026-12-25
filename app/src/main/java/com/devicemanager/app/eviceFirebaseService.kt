package com.devicemanager.app
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager

class DeviceFirebaseService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        getSharedPreferences(
            "device_manager",
            MODE_PRIVATE
        ).edit()
            .putString("fcm_token", token)
            .apply()
    }

    override fun onMessageReceived(message: RemoteMessage) {
        if (message.data["action"] == "refresh") {
            val request =
                OneTimeWorkRequestBuilder<DeviceWorker>().build()

            WorkManager.getInstance(applicationContext)
                .enqueue(request)
        }
    }
}
