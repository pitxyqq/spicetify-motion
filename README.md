# Spicetify Motion

[Spicetify for Android](https://github.com/spicetify/morphe-patches), with
animated themes. It does everything the original does, and a theme can also
bring a moving emblem, a backdrop made from the playing artwork, and effects
that follow the bass.

<img src=".github/images/themes.jpg" alt="The same home page three times: without a theme, with a color theme, and with an animated theme whose headphones logo moves behind the page" width="720">

*Shown in this project's test app, which stands in for Spotify.*

This repository publishes patch source and bundles for use with
[Morphe](https://morphe.software/), not Spotify APKs. It is a separate project
from Spicetify, Morphe and Spotify.

<!-- prettier-ignore -->
> [!NOTE]
> These patches target Spotify 9.2.4.2644, ARM64. Other Spotify versions are
> not supported. Themes need Android 11 or later.

> [!WARNING]
> Animated themes can flash the screen with the music. Flashes are held under
> three a second, and **Screen flash** on the effects page turns them off. If
> flashing lights can harm you, turn off **Cinematic Mode** there, or use a
> theme that isn't animated.

- [Install](#install)
- [Use an animated theme](#use-an-animated-theme)
- [Write an animated theme](#write-an-animated-theme)
- [What each patch does](#patches)

## Install

[**➕ Add Spicetify Motion to Morphe**](https://morphe.software/add-source?github=pitxyqq/spicetify-motion/tree/main)

Open this link on Android with [Morphe Manager](https://morphe.software/) installed,
then confirm the source. The files themselves are on the
[releases page](https://github.com/pitxyqq/spicetify-motion/releases).

This is an early version. The animations were tested on Android 11 and 14
emulators with a stand-in app, not yet in Spotify itself. Please
[report](https://github.com/pitxyqq/spicetify-motion/issues) what looks wrong.

<!-- prettier-ignore -->
> [!IMPORTANT]
> Spicetify Motion takes the place of the original Spicetify source. Both change
> the same parts of Spotify, so in Manager turn on the patches of one of them, not both.
> The same goes for Israel Cinema, which this project grew from.

A patched APK uses a different signing certificate from stock Spotify. Installing it with
the same package name requires removing stock Spotify first, which removes
its local app data and downloads. Keep Manager's signing key for future
updates; a different key requires another uninstall.

To patch Spotify, start with the link above. To add the source by hand instead:

1. In Manager, open **Sources**, select **Add**, and choose **Remote**. Turn off
   the original Spicetify source if you have it.
2. Paste this address, then select **Add**.

   ```text
   https://raw.githubusercontent.com/pitxyqq/spicetify-motion/refs/heads/main/patches-bundle.json
   ```

3. Return to the app list. Spotify appears with the target version
   `9.2.4.2644`, ARM64 build `148916300`.
4. To change which patches you install, open **Settings > Advanced** and
   enable **Expert mode** before selecting Spotify.
5. Select **Spotify**, choose **No, I already have an APK**, and select your
   original APK or split-APK archive. To use Android's system picker without
   granting **All files access**, turn off **Settings > System > Custom file
   picker** in Manager first.
6. In Expert mode, adjust the selection, then select **Proceed to patching**.
   To add server files, select **Local files from a server**.
7. Wait for **Patching complete**, then select **Install**. If Manager reports
   a certificate conflict, uninstall the existing app only after accepting
   the data loss described above. Confirm installation in Android's dialog.
8. Open Spotify from Android's app launcher. Sign in if needed.

Keep your own stock APK or split-APK archive for patching; the repository does
not distribute Spotify.

Patching refuses an APK whose classes differ from the ones the patches were
written against. They were checked against this file, the universal build from
APKMirror:

- File name: `com.spotify.music_9.2.4.2644-148916300_minAPI24(arm64-v8a,armeabi-v7a,x86,x86_64)(nodpi)_apkmirror.com.apk`
- SHA-256: `997b1abe9c5f47df677d3d2d8ec05d5333e968fa89f51cc1cddfc03aad7ec82c`
- Signed by Spotify, certificate SHA-256:
  `6505b181933344f93893d586e399b94616183f04349cb572a9e81a3335e28ffd`

If patching fails with "Spotify settings ABI changed", compare your file with
these values (`sha256sum` and `apksigner verify --print-certs`) before
reporting it, and include the result.

## Use an animated theme

1. In Spotify, open **Settings and privacy > Spicetify > Appearance >
   Spicetify Marketplace**.
2. Pick a theme that is animated. **Israel**, near the top, is this project's
   example. Search for `animated` to find others that say so.
3. Choose its colors, then let Spotify restart.

A button with the theme's emblem then sits on the right edge of the screen. Drag
it up or down, or tap it for the theme's effects: the visualizer, previews, a
switch for each thing the theme does, and how strong it is. The same page is
under **Appearance > Theme effects**. What you switch off stays off with every
theme, and no theme can switch it back on.

Themes without animations work as they do in the original.

### Why it asks for the microphone permission

To follow the beat, the app has to measure the sound the phone is playing.
Android puts that behind the permission it calls **Record audio** or
**Microphone**. Spotify's own app already lists that permission, so the patch adds none.

- Only the sound the phone plays is measured, through Android's
  [Visualizer](https://developer.android.com/reference/android/media/audiofx/Visualizer).
  The microphone itself is never opened.
- The app turns each moment into a few loudness numbers and forgets it. Nothing
  is recorded, saved or sent.
- It's asked for only when you tap **Bass sync** on the effects page. A theme
  can't ask. Without it, everything but the beat effects works.

## Write an animated theme

An animated theme is an ordinary Spicetify theme with one more file,
`android.json`, beside its `color.ini`. The smallest one:

```json
{ "version": 1, "emblem": { "image": "logo.png" } }
```

That gives your logo a glow, a slow turn behind Spotify's pages, the playing
artwork as a backdrop, and a pulse on every bass hit.

`android.json` is only a description. Nothing in it runs, and no code is ever
downloaded from a theme.

To publish one:

1. Make a theme repository the
   [Spicetify Marketplace](https://github.com/spicetify/marketplace/wiki/Publishing-to-Marketplace)
   can list: a `manifest.json`, a `color.ini`, and the `spicetify-themes` topic.
2. Put `android.json`, and any picture it names, in the same folder as
   `color.ini`.
3. Add `animated` to the `tags` in `manifest.json`, so people can search for it.

Desktop Spicetify and the original Spicetify for Android ignore the extra file
and use the colors.

### Everything it can say

This is the whole [Israel example](examples/israel/android.json). Only `version`
is required.

```json
{
  "version": 1,
  "name": "Israel",
  "emblem": {
    "path": "M0 -80 L-69.3 40 H69.3 Z M0 80 L69.3 -40 H-69.3 Z",
    "box": [-100, -100, 200, 200],
    "style": "outline",
    "width": 6,
    "glow": true,
    "orbits": true,
    "size": 1,
    "opacity": 0.5,
    "motion": "spin",
    "seconds": 54
  },
  "backdrop": { "artwork": true, "grain": true, "vignette": true, "lines": true },
  "effects": {
    "hit": ["pulse", "lines"],
    "big": ["flare", "nudge", "flash", "shockwave", "glow", "camera"],
    "drop": ["bars", "sweep"],
    "song": ["sweep", "shockwave"]
  },
  "intro": { "text": "ISRAEL" }
}
```

| Field | What it is | Without it |
| --- | --- | --- |
| `version` | `1` | Required |
| `name` | The theme's name on its effects page, up to 40 characters | Its name in the Marketplace |
| `emblem.path` | The shape, as SVG path data (the `d` of a `<path>`), up to 20,000 characters | |
| `emblem.box` | The area the path is drawn in: `[x, y, width, height]`, as in an SVG's `viewBox` | `[0, 0, 100, 100]` |
| `emblem.image` | A PNG up to 2 MB, instead of a path. Give it a clear background | |
| `emblem.style` | `outline` or `fill`, for a path | `outline` |
| `emblem.width` | The outline's width, in the box's units | 3% of the box |
| `emblem.glow` | A glow in the accent color | `true` |
| `emblem.orbits` | Two thin rings around it | `false` |
| `emblem.size` | 0.2 to 1.5 | `1` |
| `emblem.opacity` | 0.1 to 1 | `0.5` |
| `emblem.motion` | `spin`, `swing`, `float`, `breathe` or `still` | `spin` |
| `emblem.seconds` | How long one turn, or one movement there and back, takes: 2 to 300 | `54` for `spin`, `8` for the others |
| `backdrop.artwork` | The playing artwork, blurred, behind the pages | `true` |
| `backdrop.image` | Your own picture behind everything: a PNG or JPEG up to 8 MB | Light in the scheme's colors |
| `backdrop.grain` | Film grain | `false` |
| `backdrop.vignette` | Dark edges | `false` |
| `backdrop.lines` | A glowing line under the status bar and above the player | `false` |
| `effects.hit` | What every bass hit does | `["pulse"]` |
| `effects.big` | What each song's biggest hits add | Nothing |
| `effects.drop` | What a drop adds, when the bass returns after a break | Nothing |
| `effects.song` | What a new song does | Nothing |
| `intro.text` | A word the emblem draws itself above when Spotify starts, up to 16 characters | No opening titles |

| Effect | What it does |
| --- | --- |
| `pulse` | The emblem swells and brightens |
| `lines` | The two lines flare |
| `flare` | A streak of light across the middle |
| `nudge` | The mini player hops |
| `flash` | The screen lights up |
| `shockwave` | The emblem's outline flies outwards |
| `glow` | A burst of light in the center |
| `camera` | The pages push towards you |
| `bars` | Black cinema bars close in for a moment |
| `sweep` | A band of light crosses the screen |

Good to know:

- Every color comes from the chosen scheme in `color.ini`. `button` is the light,
  `button-active` its brighter part when it is brighter, `highlight` the glow at
  the top, and `main` the darkness behind it all. Several schemes give people
  several versions of the same animation.
- Pictures are named by file name, or a path below `android.json`'s folder, in
  letters, digits, `-`, `_` and `.`. Web addresses and `..` are refused.
- `backdrop.image` replaces the still background that the theme's CSS would have
  brought, so the emblem isn't seen twice.
- A number outside its range is brought into it. A field or effect this version
  doesn't know is skipped.
- If the file has a mistake, the Marketplace says what it is and offers the
  theme's colors alone.
- A person's own switches always win, and no theme can flash more than three
  times a second.

## Patches

Morphe Manager recommends seven patches. To install **Local files from a
server**, select it in **Expert mode**. After installation, customize the
patches in Spotify's Spicetify settings.

Server files stream from an HTTPS WebDAV folder or a Jellyfin library. They
also add server albums and artists to Your Library, after
Spotify's own items, with a filter chip named after the provider (for example
**Jellyfin**) that shows only server items. Tapping a server album opens it and
plays it in order through Spotify's player; tapping an artist opens the artist.
Playback needs Spotify's **Local audio files** setting (Settings → Apps and
devices). The last completed scan is saved on the device, so server items are
available as soon as Spotify starts while a fresh scan runs. This was tested on a
Pixel 8 with a 35,000-track Jellyfin library.

| Patch | Recommended in Morphe | Behavior |
| --- | --- | --- |
| Clean sharing links | Yes | Removes `si`, `pi`, and known `utm_*` parameters from `open.spotify.com` links. Preserves timestamps, context, other parameters, and fragments. |
| Theme colors | Yes | Choose a theme such as OLED, Midnight, or Nord in Spicetify settings, apply a community theme's colors and background image from the Spicetify Marketplace, paste a desktop Spicetify theme's `color.ini`, or pick background, surface, and accent colors yourself, then restart Spotify when it offers. A theme with an `android.json` is animated. Requires Android 11 or later. Hardcoded colors and some screens keep Spotify's colors. |
| Pin shortcuts on Home | Yes | Pins playlists, albums or Liked Songs from your library first on Home, in the order you pick them. Pins show as Spotify's own shortcut tiles, even when Spotify's Home leaves them out, and **Show only my pins** hides Spotify's other shortcuts. Configure pins in Spotify's Spicetify settings, then restart Spotify. |
| Spicetify extensions | Yes | Android versions of Spicetify extensions, each off until you turn it on in the Spicetify Marketplace's **Extensions** tab. **Trash Bin**: throw a song or an artist away from its **...** menu, and Spotify skips that song, or the artist's songs, whenever they play, as the desktop extension does. The trash list exports and imports in the desktop format. **Hide podcasts**: hides podcasts and episodes on Home and in Search, and their filters there and in Your Library, as the desktop extension does. Its **Also hide audiobooks** switch, on by default, hides audiobooks the same way. **Play a random song**: plays one song from all of Spotify, found with a Web API search, or from your library, from a **Random** pill next to **All** on Home or from its sheet in Spicetify settings. **Shuffle+**: plays a playlist, album, or Liked Songs in a truly random order, as the desktop extension does. Long-press the shuffle button in Now Playing, where a tap still toggles Spotify's shuffle, choose **Shuffle+ this playlist** in the **...** menu of a playlist or Liked Songs, even with nothing playing, or use its sheet in Spicetify settings. **More ports**: WikiFy, What It Means, YT Video, Extended copy, Image opener, Display full Album date, What's That Genre?, WhoAdded, Find Duplicates, Auto Skip, Skip by duration, Skip after timestamp, AI Band Blocker, Basify, SkipStats, Session Stats, Star Ratings, Writeify, Playlists with this song, Playlist intersection, Find duplicate tracks, All of Artist, Play without Context, Context Switcher, LuckyLP, Autoplay, Weighted Playlists, Bookmark, Loopy Loop, Skip song part, Play Next and Queue Time. The Marketplace says what each one does. |
| Hide Home and Browse ads | Yes | Hides image and video brand-ad sections on Home and Browse. |
| Hide player ad cards | Yes | Hides image brand-ad cards and embedded ad pages in Now Playing. |
| Hide Premium tab | Yes | Hides the Premium navigation tab. Change this in Spicetify settings, then restart Spotify. |
| Local files from a server | Opt-in | Streams an HTTPS WebDAV folder or Jellyfin library into Local Files and Your Library, with its own filter chip. Requires Android 8 or later, byte-range support, and Spotify's Local audio files setting; configure the server in Spotify's Spicetify settings. Not available for root mount installs, because its track provider and server browser must be in the manifest. |

<!-- PATCHES_START EXPANDED -->
> **[v0.1.0](https://github.com/pitxyqq/spicetify-motion/releases/tag/v0.1.0)**&nbsp;&nbsp;•&nbsp;&nbsp;`main`&nbsp;&nbsp;•&nbsp;&nbsp;8 patches total
<details open>
<summary>📦 Spotify&nbsp;&nbsp;•&nbsp;&nbsp;8 patches</summary>
<br>

**🎯 Supported versions:**

| 9.2.4.2644 |
| :---: |

| 💊&nbsp;Patch | 📜&nbsp;Description | ⚙️&nbsp;Options |
|----------|----------------|-----------|
| [Clean sharing links](#clean-sharing-links) | Removes sharing identifiers and marketing parameters from open.spotify.com links. Keeps playback timestamps, context, and other parameters. |  |
| [Hide Home and Browse ads](#hide-home-and-browse-ads) | Hides image and video brand-ad sections on Home and Browse. Does not suppress audio ads, player ads, or upgrade prompts. Experimental. |  |
| [Hide Premium tab](#hide-premium-tab) | Hides the Premium navigation tab. Change this in Spicetify settings, then restart Spotify. Does not change your subscription or remove other ads. |  |
| [Hide player ad cards](#hide-player-ad-cards) | Hides image brand-ad cards and embedded ad pages in Now Playing. Does not suppress audio ads or other player overlays. Experimental. |  |
| [Local files from a server](#local-files-from-a-server) | Streams audio from an HTTPS WebDAV folder or Jellyfin music library into Local Files and Your Library. Configure the server in Spicetify settings; playback needs Spotify's Local audio files setting. Experimental; requires byte-range support. Not available for root mount installs. |  |
| [Pin shortcuts on Home](#pin-shortcuts-on-home) | Pick playlists, albums or Liked Songs to pin first on Home, or turn on Show only my pins to hide Spotify's other shortcuts. Pins are saved on this device; restart Spotify after changing them. |  |
| [Spicetify extensions](#spicetify-extensions) | Adds Android versions of Spicetify extensions to the Spicetify Marketplace's Extensions tab, in Spicetify settings, each off until you turn it on. Trash Bin skips the songs and artists you throw away, Play a random song adds a Random pill on Home, Shuffle+ plays in a truly random order from a long press on Now Playing's shuffle button or a playlist's menu, and Hide podcasts hides podcasts and episodes, and audiobooks unless you turn that off. Also: WikiFy, What It Means, YT Video, Extended copy, Image opener, Display full Album date, What's That Genre?, WhoAdded, Find Duplicates, Auto Skip, Skip by duration, Skip after timestamp, AI Band Blocker, Basify, SkipStats, Session Stats, Star Ratings, Writeify, Playlists with this song, Playlist intersection, Find duplicate tracks, All of Artist, Play without Context, Context Switcher, LuckyLP, Autoplay, Weighted Playlists, Bookmark, Loopy Loop, Skip song part, Play Next and Queue Time. |  |
| [Theme colors](#theme-colors) | Choose a theme, such as OLED, or your own colors in Spicetify settings. Requires Android 11 or later. Themes with an android.json are animated. Some screens and hardcoded colors keep Spotify's colors. |  |

</details>

<!-- PATCHES_END -->

## Change settings in Spotify

Patched Spotify has a **Spicetify** row in its settings.

1. Open your profile menu, then **Settings and privacy**.
2. Scroll down and select **Spicetify**, just above **Log out**.
3. Turn **Clean sharing links** on or off. The next share uses your choice
   immediately. The setting survives restarting Spotify.

Only installed patches appear here, grouped by category. With **Theme colors**
installed, **Appearance** lists themes, including OLED and, on Android 12 or
later, Material You, and a **Custom** option for picking background, surface,
and accent colors. **Spicetify Marketplace** lists the community themes the
desktop Marketplace offers, most stars first, with previews and search. Tap one
to download its `color.ini` and choose a color scheme. Its colors apply, and
so does the background image it shows on desktop when its scripts or
`user.css` name one, as Hazy's and CyberNight's do. The list is kept for six
hours, and **Refresh** reloads it from GitHub. **Galaxy V2**, pinned at the
top, brings Galaxy's colors and background image. A background image shows
behind Spotify's main screen, whose pages turn see-through over it, and
**Appearance** offers **Blur background image** while one is in use.
**Paste a Spicetify theme** takes a desktop theme's
`color.ini`, or CSS with `--spice-*` colors, and lets you choose its color
scheme and an accent key such as Catppuccin's `mauve`. Settings that Spotify
reads at startup, such as themes, offer to restart Spotify for you. Home pins and server files have their own
controls here when installed.

With **Spicetify extensions** installed, **Extensions** on the Spicetify page
shows how many are on and opens a page listing them, each with its latest
status. Tap one for its switch and its own controls, such as Trash Bin's
**Export**, **Import** and **Clear**. **Spicetify Marketplace** there opens the
Marketplace on its **Extensions** tab, which only this patch adds: an
extension with an Android
version comes first, with a switch, and any other says **Desktop only** and
opens its GitHub page. Without Theme colors, the **Themes** tab says what its
themes need.

For server files, enter an HTTPS WebDAV folder URL and credentials in
**Spicetify**, turn on **Use server files**, then select **Save and scan**.
After **Tracks ready** appears, return to **Settings and privacy > Apps and
devices**, enable **Local audio files**, then open **Local Files** in your
library. The server must support byte-range requests.

To update an existing Manager-signed installation, update **Spicetify Motion**
in **Sources**, open Spotify's entry in Manager, and select **Patch**.
Install the resulting APK with the same Manager signing key to preserve app
data. If Android reports a certificate conflict, stop and check the signing
key before considering an uninstall.

## Return to stock Spotify

Uninstall the patched Spotify app, then reinstall the official Spotify app
from Google Play and sign in again. Uninstalling removes local app data and
downloaded music. Stock Spotify uses a different signing certificate, so it
cannot replace a Manager-signed installation through a normal app update.

## Try a local build

Build the bundle using the [development instructions](CONTRIBUTING.md), then
load `patches/build/libs/patches-*.mpp` in
[Morphe Desktop](https://github.com/MorpheApp/morphe-desktop). Select your own
stock Spotify APK or split-APK archive matching the declared target.

Keep the patcher's signing key if you use Desktop for later updates. A
Desktop-signed APK and a Manager-signed APK can use different keys.

## Development

Read [CONTRIBUTING.md](CONTRIBUTING.md) for setup, tests, and release steps.

This project is a fork of
[spicetify/morphe-patches](https://github.com/spicetify/morphe-patches), whose
authors made everything here but the animated themes. The animations grew from
[Israel Cinema](https://github.com/pitxyqq/spicetify-israel-theme-mobile). It is
independent of Spicetify, Spotify and the Morphe project. Please report problems
with it [here](https://github.com/pitxyqq/spicetify-motion/issues), not to them.

## License

The patch code is licensed under [GPL-3.0](LICENSE), with the upstream
[NOTICE](NOTICE) retained. See [third-party sources](THIRD_PARTY_NOTICES.md)
for the template and historical implementations used during development.
