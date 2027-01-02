package tk.glucodata.ui

import android.content.pm.ActivityInfo
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import tk.glucodata.Applic
import tk.glucodata.Log
import tk.glucodata.MainActivity
import tk.glucodata.R
import tk.glucodata.ui.data.GlucoseRepository

object ComposeUiBridge {
    @JvmField
    var isComposeUiActive: Boolean = true

    @JvmField
    var repository: GlucoseRepository? = null

    @JvmStatic
    fun setupComposeUi(activity: MainActivity): GlucoseRepository {
        isComposeUiActive = true

        // Allow natural portrait orientation with sensor auto-rotation
        try {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } catch (_: Throwable) {}

        val repo = GlucoseRepository(activity.lifecycleScope)
        repo.followVisibility(activity.lifecycle)
        repository = repo
        if (tk.glucodata.BuildConfig.DEBUG &&
            activity.intent?.getBooleanExtra("debug_demo_data", false) == true
        ) {
            repo.enableDebugDemoData()
        }
        tk.glucodata.alerts.AlertStore.ensureLoaded(activity)
        tk.glucodata.alerts.AlertSync.pushConfig()
        tk.glucodata.ui.sync.DisplaySync.request()

        activity.setContent {
            JugglucoApp(
                repository = repo,
                onTriggerNfcScan = {
                    try {
                        // The activation overlay shows what to do, or why it does not work.
                        val problem = activity.nfcProblem()
                        when {
                            problem != 0 -> repo.reportSensorActivationFailure(activity.getString(problem))
                            !activity.setnfc() -> repo.reportSensorActivationFailure()
                        }
                    } catch (e: Throwable) {
                        Log.stack("ComposeUiBridge", "onTriggerNfcScan", e)
                        repo.reportSensorActivationFailure()
                    }
                },
                onTriggerQrScan = {
                    try {
                        val photoScan = Class.forName("tk.glucodata.PhotoScan")
                        val scanMethod = photoScan.getMethod("scan", MainActivity::class.java, Int::class.javaPrimitiveType)
                        scanMethod.invoke(null, activity, MainActivity.REQUEST_BARCODE)
                    } catch (e: Throwable) {
                        Applic.showMessage(R.string.sensor_pairing_compose_nfc_only)
                    }
                },
                onOpenLegacyView = {
                    switchToLegacyView(activity)
                },
                onExportData = {
                    // Handled within Compose UI by dedicated ExportScreen
                }
            )
        }

        return repo
    }

    @JvmStatic
    fun reportSensorTagRead() {
        repository?.reportSensorTagRead()
    }

    @JvmStatic
    fun reportSensorActivationCommand(success: Boolean) {
        repository?.reportSensorActivationCommand(success)
    }

    @JvmStatic
    fun reportSensorActivated(sensorName: String) {
        repository?.reportSensorActivated(sensorName)
    }

    @JvmStatic
    fun reportSensorActivationFailure(reason: String? = null) {
        repository?.reportSensorActivationFailure(reason)
    }

    @JvmStatic
    fun switchToLegacyView(activity: MainActivity) {
        isComposeUiActive = false
        val c = activity.curve
        if (c != null) {
            activity.setContentView(c)
            activity.applyScreenOrientation(activity.resources.configuration)
            c.requestRender()
            MainActivity.setonback {
                switchToComposeUi(activity)
            }
        }
    }

    @JvmStatic
    fun switchToComposeUi(activity: MainActivity) {
        setupComposeUi(activity)
    }
}
