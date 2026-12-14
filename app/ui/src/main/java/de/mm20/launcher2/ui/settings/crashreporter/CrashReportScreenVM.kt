package de.mm20.launcher2.ui.settings.crashreporter

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import de.mm20.launcher2.crashreporter.CrashReport
import de.mm20.launcher2.crashreporter.CrashReporter
import kotlinx.coroutines.flow.flow
import java.io.File

class CrashReportScreenVM : ViewModel() {
    fun getCrashReport(fileName: String) = flow<CrashReport?> {
        emit(CrashReporter.getCrashReport(fileName))
    }

    fun getDeviceInformation(context: Context): String {
        return CrashReporter.getDeviceInformation(context)
    }

    fun shareCrashReport(context: Context, crashReport: CrashReport) {

        val uri = FileProvider.getUriForFile(
            context,
            context.applicationContext.packageName + ".fileprovider",
            File(crashReport.filePath)
        )
        val intent = Intent(Intent.ACTION_SEND)
        intent.type = "*/*"
        intent.putExtra(Intent.EXTRA_TEXT, CrashReporter.getDeviceInformation(context))
        intent.putExtra(Intent.EXTRA_STREAM, uri)
        context.startActivity(Intent.createChooser(intent, "Share via"))
    }

}
