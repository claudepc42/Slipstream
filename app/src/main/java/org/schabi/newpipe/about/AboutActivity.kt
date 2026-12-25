package org.schabi.newpipe.about

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.BuildConfig
import org.schabi.newpipe.R
import org.schabi.newpipe.util.ThemeHelper
import org.schabi.newpipe.util.external_communication.ShareUtils
import org.schabi.newpipe.windtunnel.OverlaySheets
import org.schabi.newpipe.windtunnel.SystemBars
import org.schabi.newpipe.windtunnel.WindTunnelTheme

/** Where the app comes from, and what it is made of. */
class AboutActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.setTheme(this)
        SystemBars.clear(this)
        super.onCreate(savedInstanceState)
        setTitle(R.string.tab_about)
        setContent {
            WindTunnelTheme {
                val parts by produceState(emptyList<LicensedPart>()) { value = withContext(Dispatchers.IO) { Licenses.parts(this@AboutActivity) } }
                AboutScreen(BuildConfig.VERSION_NAME, parts, ::open, ::showLicense) { onBackPressedDispatcher.onBackPressed() }
            }
        }
    }

    override fun onDestroy() {
        OverlaySheets.forget(this)
        super.onDestroy()
    }

    private fun open(url: String) = ShareUtils.openUrlInBrowser(this, url)

    private fun showLicense(part: LicensedPart) {
        OverlaySheets.show(this, part.name, part.license, scrolls = false) { LicenseText(part, ::open) }
    }
}
