package org.schabi.newpipe.about

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Immutable
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import java.io.IOException

/** Something the app is made of that others have written. */
@Immutable
data class LicensedPart(val name: String, val author: String, val license: String, val website: String?)

/** What the build has collected about the libraries in the app, and the texts of their licenses. */
object Licenses {
    private const val TAG = "Licenses"

    val NEWPIPE = LicensedPart("NewPipe", "Team NewPipe", "GPL-3.0-or-later", "https://newpipe.net/")

    /** The one part that is no library. */
    private val FONT = LicensedPart("Rounded M+ 1c", "The Rounded M+ Project Authors", "OFL-1.1", "https://fonts.google.com/specimen/M+PLUS+Rounded+1c")

    fun parts(context: Context): List<LicensedPart> {
        val libraries = try {
            context.assets.open("aboutlibraries.json").use { JsonParser.`object`().from(it) }.getArray("libraries").filterIsInstance<JsonObject>().map { library ->
                LicensedPart(
                    library.getString("name").orEmpty(),
                    library.getArray("developers").filterIsInstance<JsonObject>().firstOrNull()?.getString("name").orEmpty(),
                    library.getArray("licenses").filterIsInstance<String>().firstOrNull().orEmpty(),
                    library.getString("website")
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Could not read the list of libraries", e)
            emptyList()
        }
        return (libraries + FONT).sortedBy { it.name.lowercase() }
    }

    /** @return the text of a license in lines, or nothing if it is not in the app */
    fun text(context: Context, license: String): List<String> {
        for (folder in FOLDERS) {
            try {
                return context.assets.open("$folder/$license.txt").bufferedReader().use { it.readLines() }
            } catch (_: IOException) {
                // it may be in the next one
            }
        }
        return emptyList()
    }

    private val FOLDERS = listOf("composeResources/newpipe.shared.generated.resources/files/LICENSES", "licenses")
}
