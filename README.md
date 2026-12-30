# Cocoon Shell

<div align="center">

[![Cocoon 3 banner](https://cocoon-shell.com/images/news/3.0/banner.webp)](https://cocoon-shell.com/news/cocoon-3/)

**A customisable Android frontend for retro gaming handhelds.**

[![Platform](https://img.shields.io/badge/platform-Android-green.svg)](https://www.android.com/)
[![Discord](https://img.shields.io/discord/1445504354563002429)](https://discord.gg/cocoon)

[Download](https://github.com/inssekt/CocoonFE/releases/latest) · [Wiki](https://cocoon-shell.com/wiki/) · [Themes](https://cocoon-shell.com/themes/) · [News](https://cocoon-shell.com/news/) · [Feedback](https://github.com/inssekt/CocoonFE/discussions)

</div>

> [!NOTE]
> **This is an unofficial fork.** It rewrites this repository's tools in [Blood](https://github.com/anomalyco/blood) and adds BloodyCocoon, a separate Android frontend written in Blood. Cocoon's own app isn't open source, so BloodyCocoon was written from its public description and shares none of its code or artwork. Everything from [About](#about) down describes the official Cocoon app.

## This fork

| Folder | What it is |
|---|---|
| [`tools`](tools/) | Checks and builds the platform catalogue. Replaces the Python, Ruby and Java scripts |
| [`app/core`](app/core/) | BloodyCocoon's logic: library, launching, playtime, themes and navigation |
| [`app/shell`](app/shell/) | BloodyCocoon's drawing and Android parts |

See [BENCHMARKS.md](BENCHMARKS.md) for speed, and [ROADMAP.md](ROADMAP.md) for what is done and what is next.

### Tools

Install Blood 0.0.26, then run from the repository's root:

```sh
blood run cocoon.main -- check             # check every platform and the save rules
blood run cocoon.main -- build --out dist  # build the catalogue
blood test
```

They give the same results as the originals on every file here. On unusual input they differ in these ways:

- One name is accepted wherever a list of names is.
- YAML syntax errors are worded differently, and malformed files are reported instead of ending in a traceback.
- Explicit YAML tags such as `!!int` are ignored, and `.inf` and `.nan` are refused as keys.
- `\N{name}` in a file pattern is always refused.
- An empty `action`, `am` or similar field is refused.

### App

Building needs a JDK, Clang and an Android SDK with the NDK, build-tools and a platform. On Windows, use Git Bash.

```sh
ANDROID_HOME=/path/to/sdk app/shell/build.sh   # makes app/shell/out/bloodycocoon.apk
```

It is signed with a debug key unless you set `KEYSTORE` and `KEYSTORE_PASS`. It needs Android 9 or later on 64-bit ARM.

BloodyCocoon finds games in one folder per platform and launches them with this repository's players. Files that can only belong to one console, such as `.cci` or `.gba`, are found in any of those folders. It has:

- **A home screen you arrange yourself,** with games, consoles, folders, pictures, Android widgets, and widgets for the clock, music, the Scrapbook, playtime, recent, last played and random games. Each zoom level keeps its own layout.
- **Four library layouts:** pages with a choice of rows, a scrolling grid, a carousel and Cover Flow.
- **Both screens of a dual-screen handheld.** The library is on the bottom screen. The top one shows the selected game across the whole screen: its picture and logo, or its name in lettering drawn for it. Select turns over its facts, screenshots and playtime while the games stay below. A setting trades the screens. During a game the free screen shows Now playing, and each game can open on either screen.
- **A Scrapbook** for screenshots and recordings. Each is taped in under the game that was running, and can be loved, captioned, decorated with stickers and shared that way.
- **Game videos,** on a little telly that pops up on the top screen when you stop at a game. They come from your scraper's `videos` folder or `gamelist.xml`, or from a recording in the Scrapbook. Silent by default.
- **A Theme shop** with the community's themes from [Silk Pod](https://cocoon-shell.com/themes/). Look around, search, try one on and take it off again.
- **Quick settings:** Wi-Fi, Bluetooth, Do Not Disturb, volume, brightness and a record player for whatever music app is on.
- **All apps,** in a drawer from the menu. Go through it by letter or page, search it, pin or hide apps, put one on the home screen, or open it on the screen of your choice.
- **Stickers.** There is a book of 105 to put on games. Favourites wear a heart, your most played game a crown, and anything you've played for ten hours a trophy.
- **A buddy** that reacts to what you do. It has 20 faces, each moving the way its artist animated it. It hops when you move, nods off at night when nobody plays, takes the theme's colour, and can be sent away.
- **Light and dark looks** that follow the device, nine accent colours, themes from a file, and the themes Cocoon has installed on the same device, with their wallpapers, icons, frames, sounds and music.
- **Favourites, folders, multi-select, sorting and hidden games,** and a search that filters as you type, with a keyboard made for the D-pad and thumbs.
- **Marking games as finished,** and sorting by name, last played, most played, newest or console.
- **Backups** of your home screen, folders, playtime and settings, kept in `BloodyCocoon/backups`. Restoring one backs up how things are first. If the app's own file is ever damaged, it goes back to the last good one by itself. Android widgets only come back while they are still on the home screen.
- **Playtime** with a weekly graph, details from `gamelist.xml`, pictures already saved by Cocoon or a scraper such as ES-DE, and the times most people need to finish a game.
- **Looking games up.** It finds covers, backdrops, logos, stories, screenshots and lengths for whatever is missing them, for one game or all of them. Choose another picture from a pinboard while the top screen shows it large, or tell it the right name when it found the wrong game. What a scraper or you put there is never replaced.
- **Trophies** from RetroAchievements and Steam, in a cabinet with the latest win first. The selected one stands on a pedestal on the top screen, and a finished game wears a gem.
- **Friends** from RetroAchievements and Steam, as a house whose windows light up when somebody is home. It shows what they are playing, and starts it if you have it too.
- **Controller and touch input,** with short menu sounds. It can be the home app.

The buttons are laid out the way Cocoon has them:

| Button | Does |
|---|---|
| D-pad or stick | Moves. Down from the last row reaches the dock, with its sections, search and menu, and going past the side of a page turns it |
| A / B | Play or open / back |
| A, held | Arranges the home screen: A picks a tile up and puts it down, Y resizes, X takes it off, L1 undoes, Start adds, B is done. In a list of games it marks several |
| X | Swaps the two screens, or shows a game's facts when there is only one |
| Y | Options for what is selected. There, R1 makes it a favourite and Y looks it up |
| L1 / R1 | Friends / Quick settings. R1 closes Quick settings again, and B closes either |
| L2 / R2 | Turns the page, for as long as it is held. In menus it jumps further |
| Left stick, pushed in | Changes the size of the tiles |
| Start / Select | Menu, where Start again opens the settings and Select searches / facts about the game |

Typing has its own: Y is a space, B deletes, L1 gives a capital, L2 the signs, X cancels and Start is done. Capitals, signs and putting the keyboard away have buttons for a finger too. A swipe up or down goes through menus, settings and lists, and one sideways turns the page.

**Classic buttons,** in Settings, Controls, bring back the earlier way: L1 and R1 change section, and X picks a tile up at home and sorts everywhere else.

Settings can swap A with B and X with Y separately, set how loud the sounds and the music are, and turn them, the vibration, the buddy, the videos and the moving background off. Select finds a setting by name. Everything holds still if Android is set to remove animations.

BloodyCocoon is built for the Retroid Pocket Duo and has been checked there, with 3DS games in Azahar. Other consoles have only been launched in an emulator, with stand-ins for the game players.

Some of this needs a permission, and the app asks when you first use it:

- **Do Not Disturb and brightness** each need a switch in Android's settings.
- **Music** needs notification access, which is how Android lets one app see what another plays. It reads no notifications. For an app that wasn't installed from a store, Android first wants "Allow restricted settings" from the menu on its App info page.
- **Wi-Fi** can only be switched by Android itself, so its button opens Android's panel. Bluetooth asks you to confirm.

The Theme shop uses the public address that Silk Pod's own site uses, without an account. It sends nothing about you besides what you download. Themes go in `BloodyCocoon/silk`, apart from Cocoon's own, and belong to the people who made them.

To add a theme, put a file like this in `BloodyCocoon/themes` on the device. Every colour is optional:

```json
{ "name": "Sea", "base": "dark", "back": "#0B3A4A", "panel": "#0E4557", "text": "#F7ECEF", "dim": "#9FC0CB", "accent": "#33CCFF", "wallpaper": "sea.png" }
```

#### Online

Covers, logos and screenshots from [libretro](https://thumbnails.libretro.com/) and stories from [Wikipedia](https://www.wikipedia.org/) work straight away. The rest needs a free key of your own. Each has a membership card in Settings, Online, which opens the right page and takes the key:

| Card | Gives | Where to get it |
|---|---|---|
| RetroAchievements | Trophies, friends, and how long games take | [Settings](https://retroachievements.org/settings), Authentication, web API key |
| Steam | Trophies and friends | [Web API key](https://steamcommunity.com/dev/apikey). Steam only gives one to accounts that have spent money there, and your profile's friends and game details must be public |
| SteamGridDB | Many more covers, backdrops and logos | [Preferences, API](https://www.steamgriddb.com/profile/preferences/api) |
| IGDB | Stories, pictures and how long games take | A [Twitch app](https://dev.twitch.tv/console/apps) of your own: its client ID and a client secret |

Keys are encrypted with one that Android keeps, are left out of backups, and are sent only to the site they belong to. Handing a card back wipes its key. The sites see the name and console of a game that is looked up, and nothing is asked in the background: trophies are fetched when you open them, and friends once a minute while you look at them.

- **HowLongToBeat** doesn't allow apps to read its site, so times come from IGDB and RetroAchievements, and a game's menu can open its page there.
- **Discord friends** are missing. Discord only lets registered apps read them, through a closed library, and Cocoon has since dropped them too.
- Trophies show for consoles RetroAchievements covers, and for `.steam` games.

What is found goes in `BloodyCocoon/media`. Stories from Wikipedia are under [CC BY-SA](https://creativecommons.org/licenses/by-sa/4.0/) and say so, and artwork belongs to the people who made it. Looking up with libretro and Wikipedia was checked on the Duo. The four that need a key have only been checked against stand-ins that answer the way their documentation says.

#### Credits

The Android host code in `app/shell/android/host` and `app/shell/java/org/bloodlang` comes from Blood, under its [MIT licence](app/shell/android/LICENSE-blood). The text font is [Nunito](app/shell/assets/Nunito-OFL.txt), under the SIL Open Font License. The stickers come from [Trazo](https://trazo.akoder.xyz/) and the buddy's faces from [Winkfold](https://winkfold.akoder.xyz/), both under the [MIT licence](app/shell/assets/stickers-MIT.txt); [`stickers/make.py`](app/shell/stickers/make.py) cuts them out, and leaves out the ones that show other people's characters. [`stickers/blots.py`](app/shell/stickers/blots.py) turns the faces and their animations into numbers that the app draws from. The icons and sounds were made for this app by [`icons/make.py`](app/shell/icons/make.py) and [`sounds/make.py`](app/shell/sounds/make.py), and [`Press.java`](app/shell/java/dev/bloodycocoon/Press.java) draws the console tiles, lettering, scenes and the buddy itself. The look is inspired by Cocoon and [iiSU](https://github.com/iisu-network/iiSU). BloodyCocoon has no connection to either, and contains none of their artwork or sounds. Themes installed for Cocoon are only read from the device they are on, and shop themes are downloaded only when you pick them.

## About

Cocoon is an emulation frontend (similar to EmulationStation & Pegasus) which acts as an application to organise your library and launch games through Emulators. 

While we currently only have an Android release, we are actively working on cross-platform releases such as Linux and Windows.

<p align="center">
  <img src="https://cocoon-shell.com/images/news/3.0/preview1.webp" alt="Cocoon 3 home screen in light mode" width="49%">
  <img src="https://cocoon-shell.com/images/news/3.0/preview2.webp" alt="Cocoon 3 home screen in dark mode" width="49%">
</p>

## Features

### Library and Layout

- **Customisable grid:** Each zoom level has its own saved layout. Page Mode provides a fixed grid made from discrete, swipeable pages, with control over the number of rows and columns.
- **Widgets:** Place Cocoon’s clock, Recently Played, Last Played, music player, image pin, Picnic, Log, and Random Game widgets alongside your games, or use a native Android widget from any app.
- **Single and dual screen:** Single-row layouts are available in Standard, Carousel, and Cover Flow styles. Cocoon supports single and dual-screen devices including the AYN Thor, Anbernic RG DS, and AYANEO Pocket DS.
- **External displays:** Cocoon moves cleanly between single and dual-screen layouts, and a docked setup can use up to five rows to make the most of the larger display.
- **Search and organisation:** Search the game library, multi-select games, and bulk move or remove them. Games can live in multiple folders through shortcuts.

### Game Details and Play

- **Game info:** The info screen has three tabs: Game Info, Achievements, and Activity Log. Game Info includes a description, gameplay or trailer video, screenshots, and HowLongToBeat badges.
- **Achievements:** The Achievements tab shows recently earned RetroAchievements, completion progress, and Steam achievements.
- **Activity:** The Activity Log tab breaks your tracked playtime into useful stats and a graph of your playing habits throughout the week.
- **Now Playing:** On dual-screen devices, Now Playing displays game art, session info, and quick access to the dock.
- **Sessions:** Cocoon tracks playtime down to the second. Sessions pause when Cocoon loses focus of the game and resume automatically when the game comes back into focus.

### Tools and Integrations

- **Pods:** Pods are mini apps for single and dual-screen devices. Log tracks playtime and game statistics, while Picnic organises screenshots by game.
- **Scraping:** Scraping sources include LaunchBox, IGDB, HowLongToBeat, ScreenScraper, and SteamGridDB. Sources can be arranged by priority, with control over the included media types.
- **Status and social:** Quickly toggle Wi-Fi, Bluetooth, Do Not Disturb, and more without leaving Cocoon. You can see Discord friends and their game activity, Steam friends with game activity and messages, plus Android conversations from Discord and any other supported messaging app.

<p align="center">
  <img src="https://cocoon-shell.com/images/news/3.0/hltbgameinfo.webp" alt="Game info tab with HowLongToBeat times, screenshots, and game details" width="32%">
  <img src="https://cocoon-shell.com/images/news/3.0/achievementstab.webp" alt="Recent achievements shown beside the selected game" width="32%">
  <img src="https://cocoon-shell.com/images/news/3.0/logtab.webp" alt="Activity Log tab showing playtime and a weekly graph" width="32%">
</p>

## Themes

Silk Pod is Cocoon’s community theme and asset store. Browse, download, and install themes and asset packs made by other users, or submit your own.

Themes are modular and dynamically loaded. Choose individual colours, wallpapers, icons, smart folder artwork, sound effects, and music from different themes to create your own combination.

The [Theme Studio](https://cocoon-shell.com/themes/create/) provides a live dual-screen preview and exports ready-to-use ZIPs for Cocoon or Silk Pod. The Glass surface material includes controls for blur, refraction, tint, and rim highlight.

<p align="center">
  <img src="https://cocoon-shell.com/images/news/3.0/silk2.webp" alt="Browsing and previewing a theme in Silk Pod" width="70%">
</p>

## Installation

[<img src="https://raw.githubusercontent.com/ImranR98/Obtainium/refs/heads/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="55">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22rip.moth.cocoonshell%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Finssekt%2FCocoonFE%22%2C%22author%22%3A%22inssekt%22%2C%22name%22%3A%22CocoonFE%22%2C%22preferredApkIndex%22%3A0%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Atrue%2C%5C%22fallbackToOlderReleases%5C%22%3Atrue%2C%5C%22filterReleaseTitlesByRegEx%5C%22%3A%5C%22%5C%22%2C%5C%22filterReleaseNotesByRegEx%5C%22%3A%5C%22%5C%22%2C%5C%22verifyLatestTag%5C%22%3Afalse%2C%5C%22sortMethodChoice%5C%22%3A%5C%22date%5C%22%2C%5C%22useLatestAssetDateAsReleaseDate%5C%22%3Afalse%2C%5C%22releaseTitleAsVersion%5C%22%3Afalse%2C%5C%22trackOnly%5C%22%3Afalse%2C%5C%22versionExtractionRegEx%5C%22%3A%5C%22%5C%22%2C%5C%22matchGroupToUse%5C%22%3A%5C%22%5C%22%2C%5C%22versionDetection%5C%22%3Atrue%2C%5C%22releaseDateAsVersion%5C%22%3Afalse%2C%5C%22useVersionCodeAsOSVersion%5C%22%3Afalse%2C%5C%22apkFilterRegEx%5C%22%3A%5C%22%5C%22%2C%5C%22invertAPKFilter%5C%22%3Afalse%2C%5C%22autoApkFilterByArch%5C%22%3Atrue%2C%5C%22appName%5C%22%3A%5C%22%5C%22%2C%5C%22appAuthor%5C%22%3A%5C%22inssekt%5C%22%2C%5C%22about%5C%22%3A%5C%22%5C%22%2C%5C%22refreshBeforeDownload%5C%22%3Afalse%2C%5C%22includeZips%5C%22%3Afalse%2C%5C%22zippedApkFilterRegEx%5C%22%3A%5C%22%5C%22%7D%22%2C%22overrideSource%22%3Anull%7D)

### Manual Installation

1. Download the latest APK from [Releases](https://github.com/inssekt/CocoonFE/releases/latest).
2. Enable **Install from Unknown Sources** in Android settings.
3. Install the APK.

## Setup

The setup wizard walks you through everything you need to get up and running.

See the [Cocoon Wiki](https://cocoon-shell.com/wiki/) for setup guides. The complete platform list is available in the [android](android/) folder.

The save rules Amber uses to sync emulator saves with RomM are in the [amber](amber/) folder.

## Resources

- [Cocoon website](https://cocoon-shell.com/)
- [Latest release](https://github.com/inssekt/CocoonFE/releases/latest)
- [Documentation and setup guides](https://cocoon-shell.com/wiki/)
- [Themes and asset packs](https://cocoon-shell.com/themes/)
- [Release news](https://cocoon-shell.com/news/)

## Support

For bug reports and feature requests, please use [GitHub Discussions](https://github.com/inssekt/CocoonFE/discussions). For general help and community chat, [join our Discord](https://discord.gg/cocoon).

## Acknowledgments

- **ScreenScraper.fr:** Game metadata and ROM information
- **SteamGridDB:** High-quality game artwork
- **Daijisho:** A great curated collection of platforms and players that we use as a base
