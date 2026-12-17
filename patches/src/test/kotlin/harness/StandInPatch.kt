package harness

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.spicetify.patches.spotify.settings.enableSetting
import app.spicetify.patches.spotify.theme.injectThemeTables
import app.spicetify.patches.spotify.theme.themeComposePatch
import app.spicetify.patches.spotify.theme.themeResourcesPatch

/**
 * Theme colors without the entry in Spotify's settings, which needs Spotify's own code, for the app in
 * harness/ that stands in for Spotify. harness/build.sh adds it to a copy of the real bundle; it is
 * never in a released one.
 */
@Suppress("unused")
val standInPatch = bytecodePatch(
    name = "Stand-in",
    description = "Theme colors, for the test app.",
    default = false,
) {
    extendWith("extensions/spotify.mpe")
    dependsOn(themeResourcesPatch, themeComposePatch)

    execute {
        injectThemeTables()
        enableSetting("themeColors")
        mutableClassDefBy("Lcom/spotify/music/BaseApplication;").methods.single { it.name == "onCreate" }.addInstructions(
            0,
            "invoke-static/range { p0 .. p0 }, Lapp/spicetify/extension/spotify/settings/PatchSettings;->initialize(Landroid/content/Context;)V",
        )
    }
}
