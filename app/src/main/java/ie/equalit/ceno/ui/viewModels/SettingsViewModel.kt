package ie.equalit.ceno.ui.viewModels

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.core.content.edit
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ie.equalit.ceno.ext.components
import ie.equalit.ceno.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Signature

class SettingsViewModel : ViewModel() {

    private val _notificationsPermissionStatus = MutableStateFlow(false)
    val notificationsPermissionStatus: StateFlow<Boolean> =
        _notificationsPermissionStatus.asStateFlow()

    private val _accessLocalNetworkPermissionStatus = MutableStateFlow(false)
    val accessLocalNetworkPermissionStatus: StateFlow<Boolean> =
        _accessLocalNetworkPermissionStatus.asStateFlow()

    private val _isIgnoringBatteryOptimization = MutableStateFlow(false)
    val isIgnoringBatteryOptimization: StateFlow<Boolean> =
        _isIgnoringBatteryOptimization.asStateFlow()

    fun checkPermissions(context: Context) {
        viewModelScope.launch {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                _notificationsPermissionStatus.value = context.components.permissionHandler
                    .isAllowingPostNotifications()
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
                _accessLocalNetworkPermissionStatus.value = context.components.permissionHandler
                    .isAllowingNetworkAccess()
            }

            _isIgnoringBatteryOptimization.value = context.components.permissionHandler
                .isIgnoringBatteryOptimizations()
        }
    }

    fun requestPermissions(
        activity: ComponentActivity,
        fragment: Fragment,
    ) {
        viewModelScope.launch {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val permissions = mutableListOf(Manifest.permission.POST_NOTIFICATIONS)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
                    permissions.add(Manifest.permission.ACCESS_LOCAL_NETWORK)
                }
                activity.components.permissionHandler.multiplePermissionHandler(
                    fragment,
                    permissions.toTypedArray()
                )
            } else {
                /* This is NOT Android 13, just ask to disable battery optimization */
                activity.components.permissionHandler.requestBatteryOptimizationsOff(activity)
            }

        }
    }

    fun onPermissionsGranted(
        activity: ComponentActivity,
        permissions: Map<String, Boolean>,
    ) {
        viewModelScope.launch {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                permissions.containsKey(Manifest.permission.POST_NOTIFICATIONS)
            ) {
                val isGranted = permissions[Manifest.permission.POST_NOTIFICATIONS] ?: true
                Settings.setAllowNotifications(activity, isGranted)
                activity.components.permissionHandler.requestBatteryOptimizationsOff(activity)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN &&
                permissions.containsKey(Manifest.permission.ACCESS_LOCAL_NETWORK)
            ) {
                val isGranted = permissions[Manifest.permission.ACCESS_LOCAL_NETWORK] ?: true
                Settings.setAccessNetworkPermissionGranted(activity, isGranted)
            }
        }
    }

    fun disableBatteryOpt(activity: Activity) {
        viewModelScope.launch {
            Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
                putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, activity.packageName)
                activity.startActivity(this)
            }
        }
    }

    fun notificationsPermissionsOpt(activity: Activity) {
        viewModelScope.launch {
            Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
                putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, activity.packageName)
                activity.startActivity(this)
            }
        }
    }

    fun accessLocalNetworkPermissionsOpt(activity: Activity) {
        viewModelScope.launch {
            Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
                data = Uri.fromParts("package", activity.packageName, null)
                activity.startActivity(this)
            }
        }
    }


    private val errorPageSigningKeystoreAlias = "ie.equalit.ceno.errorPageSigningKeystoreAlias"

    fun signWithAndroidKeystore(data: ByteArray): String {
        val ks = KeyStore.getInstance("AndroidKeyStore")
            .apply { load(null) }
        if (!ks.containsAlias(errorPageSigningKeystoreAlias)) {
            val spec = KeyGenParameterSpec.Builder(
                errorPageSigningKeystoreAlias,
                KeyProperties.PURPOSE_SIGN
            )
                .setDigests(KeyProperties.DIGEST_SHA256)
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                .build()
            KeyPairGenerator
                .getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore")
                .run { initialize(spec); generateKeyPair() }
        }
        val entry = ks.getEntry(errorPageSigningKeystoreAlias, null) as KeyStore.PrivateKeyEntry
        val sig = Signature.getInstance("SHA256withRSA")
            .apply {
                initSign(entry.privateKey);
                update(data)
            }
        return Base64.encodeToString(sig.sign(), Base64.NO_WRAP)
    }

    fun verifyWithAndroidKeystore(data: ByteArray, signatureBase64: ByteArray): Boolean {
        return try {
            val keyStore = KeyStore.getInstance("AndroidKeyStore")
                .apply {
                    load(null)
                }
            val certificate = keyStore.getCertificate(errorPageSigningKeystoreAlias) ?: return false
            val signatureBytes = Base64.decode(signatureBase64, Base64.NO_WRAP)

            val signature = Signature.getInstance("SHA256withRSA")
                .apply {
                    initVerify(certificate.publicKey)
                    update(data)
                }

            signature.verify(signatureBytes)
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private val errorPageSharedPreferenceKey = "ie.equalit.ceno.errorpages"

    fun isTabSessionErrorPage(
        context: Context,
        tabId: String,
        url: String
    ): Boolean {
        val sharedPref = context.getSharedPreferences(
            errorPageSharedPreferenceKey,
            Context.MODE_PRIVATE
        )

        val digest = MessageDigest.getInstance("SHA-256")
            .digest((tabId + url).encodeToByteArray())
            .toHexString()

        return digest == sharedPref.getString(tabId, digest)
    }

    fun storeErrorPageTab(
        context: Context,
        tabId: String,
        url: String
    ) {
        if (isTabSessionErrorPage(context, tabId, url))
            return

        val sharedPref = context.getSharedPreferences(
            errorPageSharedPreferenceKey,
            Context.MODE_PRIVATE
        )

        val digest = MessageDigest.getInstance("SHA-256")
            .digest((tabId + url).encodeToByteArray())
            .toHexString()

        sharedPref.edit {
            putString(tabId, digest)
        }

    }


    fun removeErrorPageTab(
        context: Context,
        tabId: String,
    ) {
        val sharedPref = context.getSharedPreferences(
            errorPageSharedPreferenceKey,
            Context.MODE_PRIVATE
        )

        sharedPref.edit {
            remove(tabId)
            apply()
        }
    }
}