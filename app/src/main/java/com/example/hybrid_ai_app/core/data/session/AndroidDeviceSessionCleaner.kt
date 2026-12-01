package com.example.hybrid_ai_app.core.data.session

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.ClearCredentialException
import com.example.hybrid_ai_app.BuildConfig
import com.example.hybrid_ai_app.core.util.AvatarFiles

private const val TAG = "DeviceSessionCleaner"

class AndroidDeviceSessionCleaner(private val context: Context) : DeviceSessionCleaner {

    override suspend fun clearCredentialState() {
        try {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        } catch (e: ClearCredentialException) {
            // Signing out must not fail because the provider could not forget the account.
            if (BuildConfig.DEBUG) Log.w(TAG, "Could not clear the credential state", e)
        }
    }

    override fun deleteAvatars() {
        AvatarFiles.deleteAll(context.filesDir)
    }
}
