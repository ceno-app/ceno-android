package ie.equalit.ceno.components

import android.content.Context
import ie.equalit.ceno.BuildConfig
import ie.equalit.ceno.EngineProvider
import ie.equalit.ceno.R
import ie.equalit.ceno.components.ceno.CenoLocationUtils
import ie.equalit.ceno.ext.application
import ie.equalit.ceno.ext.assetToString
import ie.equalit.ceno.settings.CenoSettings
import ie.equalit.ceno.settings.Settings
import ie.equalit.ceno.tabs.FailedToRetrieveResource
import ie.equalit.ouinet.Config
import ie.equalit.ouinet.OuinetBackground
import mozilla.components.support.base.log.logger.Logger
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.security.SecureRandom
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries

class Ouinet(
    private val context: Context
) {

    lateinit var config: Config

    lateinit var background: OuinetBackground

    val metricsFrontendToken = generateRandomToken()
    val proxyAccessPassword = generateRandomToken()

    fun setConfig() {
        upgradeSavedOpts()
        val dnsProtocols = if (!isDohDisabledForLocale())
            Settings.getDnsProtocols(context)
        else
            mutableSetOf("plain")
        writeErrorPageToFile(
            FailedToRetrieveResource.createErrorPage(context),
            context
        )
        val cacheType = CenoSettings.getCacheType(context)
        val injectorTlsCert = BuildConfig.INJECTOR_TLS_CERT.assetToString(context)

        val btBootstrapsByLocale = getBtBootstrapExtras() ?: emptySet()
        val btBootstrapsConfigured = CenoSettings.getLocalBTSources(context) ?: emptySet()
        val btBootstraps = btBootstrapsByLocale.union(btBootstrapsConfigured)

        val configBuilder = Config.ConfigBuilder(context)
            .setCacheHttpPubKey(BuildConfig.CACHE_PUB_KEY)
            .setInjectorTlsCert(injectorTlsCert)
            .setTlsCaCertStoreDir(context.resources.getString(R.string.cacert_file_path))
            .setCacheType(cacheType)
            .setBtBootstrapExtras(btBootstraps)
            .setListenOnTcp(context.getString(R.string.loopback_ip) + ":" + BuildConfig.PROXY_PORT)
            .setFrontEndEp(context.getString(R.string.loopback_ip) + ":" + BuildConfig.FRONTEND_PORT)
            .setErrorPagePath(getErrorPagePath())
            .setDisableBridgeAnnouncement(!CenoSettings.isBridgeAnnouncementEnabled(context))
            .setFrontEndAccessToken(metricsFrontendToken)
            .setClientCredentials("$PROXY_ACCESS_USER:$proxyAccessPassword")
            .setDnsProtocols(dnsProtocols)
            .setEnableLogFile(CenoSettings.isCenoLogEnabled(context))
            .setLogLevel(Config.LogLevel.valueOf(Settings.getLogLevel(context)))
            .setDisableOriginAccess(!CenoSettings.isOriginAccessEnabled(context))
            .setDisableInjectorAccess(!CenoSettings.isInjectorAccessEnabled(context))
            .setDisableProxyAccess(!CenoSettings.isProxyAccessEnabled(context))
            .setDropSavedOpts(false)

        if (BuildConfig.METRICS_SERVERS.isNotEmpty()) {
            val metricsPubKey =
                "-----BEGIN PUBLIC KEY-----\n" + BuildConfig.METRICS_PUB_KEY + "\n-----END PUBLIC KEY-----"
            configBuilder.setMetricsEnableOnStart(Settings.isOuinetMetricsEnabled(context))
                .setMetricsEncryptionKey(metricsPubKey)
                .setMetricsDeleteAfter(BuildConfig.METRICS_DELETE_AFTER.toString())

            BuildConfig.METRICS_SERVERS.forEach { server ->
                configBuilder.addMetricsServer(
                    server[0],
                    server[1],
                    server[2].assetToString(context),
                    server[3].toInt(),
                )
            }
        }

        if (BuildConfig.INJECTOR_CREDENTIALS != "") {
            configBuilder.setInjectorCredentials(BuildConfig.INJECTOR_CREDENTIALS)
        }

        if (BuildConfig.INJECTOR_EP != "") {
            configBuilder.setInjectorEp(BuildConfig.INJECTOR_EP)
        }

        if (cacheType == "ouisync") {
            configBuilder.setOuisyncPageIndex(BuildConfig.OUISYNC_PAGE_INDEX)
        }

        if (cacheType == "bep3-http-over-i2p") {
            configBuilder.setI2pBep3Tracker(BuildConfig.I2P_BEP3_TRACKER)
                .setEnableI2pServiceExe(getI2pdExe().toString())
                .addRequestField("X-Ouinet-Route: PublicInjector Bep3HTTPOverI2P")
        }
        config = configBuilder.build()
    }

    fun setBackground(ctx: Context) {
        background = OuinetBackground.Builder(ctx)
            .setOuinetConfig(config)
            .build()
    }

    fun updateEndpoints() {
        background.getProxyEndpoint()
            ?.also {
                EngineProvider.getOrCreateRuntime(context).settings.setProxyConfig(
                    "manual",
                    it.toString(),
                    it.toString(),
                )
                CenoSettings.setProxyEndpoint(context, it.toString())
            } ?: Logger.error("Failed to set proxyEndpoint in CenoSettings")
        background.getFrontendEndpoint()
            ?.also {
                CenoSettings.setFrontendEndpoint(context, it.toString())
            } ?: Logger.error("Failed to set frontendEndpoint in CenoSettings")
    }

    fun isDohDisabledForLocale(): Boolean {
        var countryIsoCode: String
        val locationUtils = CenoLocationUtils(context.application)
        countryIsoCode = locationUtils.currentCountry
        Logger.debug("Got country code: $countryIsoCode")
        if (countryIsoCode.isNotEmpty()) {
            // Country code found, check if DoH should be disabled for this country
            for (entry in BuildConfig.DOH_DISABLED_LOCALES) {
                Logger.debug("Entry country code: $entry")
                if (countryIsoCode == entry) {
                    return true
                }
            }
        }
        return false
    }

    private fun getBtBootstrapExtras(): Set<String>? {
        var countryIsoCode: String
        val locationUtils = CenoLocationUtils(context.application)
        countryIsoCode = locationUtils.currentCountry

        // Attempt getting country-specific `BT_BOOTSTRAP_EXTRAS` entry from BuildConfig,
        // fall back to empty BT bootstrap extras otherwise.
        var btbsxsStr = ""
        if (countryIsoCode.isNotEmpty()) {
            // Country code found, try getting bootstrap extras resource for this country
            for (entry in BuildConfig.BT_BOOTSTRAP_EXTRAS) {
                if (countryIsoCode == entry[0].split("_")[0]) {
                    btbsxsStr += entry[1]
                    btbsxsStr += " "
                }
            }
        }

        if (btbsxsStr != "") {
            // Bootstrap extras resource found
            val btbsxs: HashSet<String> = HashSet()
            for (x in btbsxsStr.split(" ")
                .toTypedArray()) {
                if (x.isNotEmpty()) {
                    btbsxs.add(x)
                }
            }
            if (btbsxs.isNotEmpty()) {
                Logger.debug("Extra BT bootstraps: $btbsxs")
                return btbsxs
            }
        }
        // else no bootstrap extras included, leave null
        Logger.debug("No extra BT bootstraps required")
        return null
    }

    private fun getErrorPagePath(): String {
        return "file://${File(context.filesDir, ERROR_PAGE).absolutePath}"
    }

    private fun writeErrorPageToFile(fileContent: String, context: Context) {
        val file = File(context.filesDir, ERROR_PAGE)
        try {
            val outputStream = FileOutputStream(file)
            outputStream.write(fileContent.toByteArray())
            outputStream.close()
        } catch (e: IOException) {
            e.printStackTrace()
        }
    }

    private fun generateRandomToken(): String {
        return buildString {
            SecureRandom().ints(0, CHAR_POOL.size)
                .limit(TOKEN_LENGTH)
                .forEach {
                    append(CHAR_POOL[it])
                }
        }
    }

    private fun getI2pdExe(): Path {
        require(!context.applicationInfo.nativeLibraryDir.isNullOrEmpty())
        val libDir: Path
        try {
            libDir = Paths.get(context.applicationInfo.nativeLibraryDir)
        } catch (exception: Exception) {
            throw Exception("native lib dir is not parseable into a path", exception)
        }
        val exePath = libDir.resolve(I2PD_EXE)

        if (!Files.exists(libDir)) {
            throw IllegalArgumentException("the dir $libDir does not exist")
        } else if (!Files.exists(exePath)) {
            val ls = libDir.listDirectoryEntries().joinToString("\n")
            throw IllegalArgumentException("the file $exePath does not exist, what exists in libDir is [$ls]")
        }
        return exePath
    }

    private fun upgradeSavedOpts() {
        // Upgrades Ouinet client's saved configuration to be compatible with v1.8.0
        // which does not have the disable-cache-access option
        val ouinetDir = Paths.get("${context.filesDir.absolutePath}/ouinet")
        if (ouinetDir.exists()) {
            val saveConfFile = File("$ouinetDir/ouinet-client.saved.conf")
            if (saveConfFile.exists()) {
                var newFileContent = ""
                saveConfFile.readLines().forEach {
                    if (!it.contains("disable-cache-access")) {
                        newFileContent += it + "\r\n"
                    }
                }
                saveConfFile.writeText(newFileContent)
            }
        }
    }

    companion object {
        private val CHAR_POOL = ('a'..'z') + ('A'..'Z') + ('0'..'9')
        const val PROXY_ACCESS_USER = "user"
        private const val TOKEN_LENGTH: Long = 27
        private const val ERROR_PAGE = "server500.html"
        private const val I2PD_EXE = "libexeci2pd.so"
    }
}
