# BloodyCocoon roadmap

Rebuild CocoonFE in Blood: port the repo's tooling, then write our own Android
app that behaves like Cocoon, since Cocoon's app source isn't public.

**How to use this list:** tick a substep only once it is built and checked, and
tick a step's own box once all its substeps are ticked. If something is dropped,
strike it through and say why.

Last updated: 30 December 2026, 16:05

## Target device: Retroid Pocket Duo, and nothing else

Read from the device itself, except where noted:

- **Top screen:** 1920x1080 at 369 dpi, 60 or 120 Hz; 5.5-inch OLED (published)
- **Bottom screen:** 1280x960 at 320 dpi, 60 or 120 Hz; 4.5-inch OLED (published)
- **Chip:** Qualcomm CQ7790S (1x A720 2.8 GHz, 4x A720 2.4 GHz, 3x A520 1.84 GHz), Adreno graphics
- **Memory and system:** 8 GB RAM, Android 16; 128 GB storage and 6,000 mAh battery (published)
- **Controls:** the D-pad has both button and axis codes; the lid has its own switch

## Part 1: First usable version

- [x] **1. Setup**
  - [x] Install Blood 0.0.26 and LLVM
  - [x] Fork CocoonFE and create the `blood-rewrite` branch
  - [x] Get the original tools running as a reference
  - [x] Install the Android SDK and an emulator

- [x] **2. Port the catalogue tools**
  - [x] YAML reader, regex checker and platform expander
  - [x] Platform checks, save rules and command line
  - [x] Catalogue output matches the original
  - [x] Compare against the original with random and corrupted input
  - [x] Switch the GitHub workflows over and remove the old scripts
  - [x] Time the new tools against the originals

- [x] **3. Prove Blood can run on Android**
  - [x] Build a signed APK without Gradle
  - [x] Draw with Vulkan in the emulator
  - [x] Commit the working starter app

- [x] **4. App logic**
  - [x] Split the app into `app/core` (logic) and `app/shell` (Android)
  - [x] Read the platform catalogue
  - [x] Scan game folders, clean up titles and read tags
  - [x] Build the launch request for each emulator
  - [x] Save and restore settings, layout and playtime
  - [x] Navigation and app state
  - [x] Read game details from `gamelist.xml`
  - [x] All logic tests pass

- [x] **5. Interface**
  - [x] Home screen and game grid
  - [x] Game artwork
  - [x] Controller and touch input
  - [x] Game details screen
  - [x] Search
  - [x] Settings
  - [x] Light and dark themes

- [x] **6. Android integration**
  - [x] Choose game folders and get storage access
  - [x] Find installed emulators and launch a game
  - [x] Track playtime when returning from a game
  - [x] Set as the home app

- [x] **7. Test and measure**
  - [x] Run through every screen in the emulator
  - [x] Fix the problems found
  - [x] Benchmark the app against Cocoon: size, startup and memory
  - [x] Write up all benchmarks, including the tools

- [x] **8. Wrap up the first version**
  - [x] Update the README and build instructions
  - [x] Commit everything
  - [x] Push to the fork

## Part 2: Matching Cocoon's features

- [x] **9. Look and feel close to Cocoon**
  - [x] Study Cocoon's public screenshots and note its layout, spacing, type and colours
  - [x] Light and dark styles close to Cocoon's, with light and dark versions of every screen
  - [x] Home screen: grid, tiles, tabs and status area
  - [x] Carousel, game details, menus, search and settings
  - [x] Brighter, more varied folder colours, checked in light and dark
  - [x] Selection glow, transitions and a gently animated background
  - [x] Original icons and artwork, with our own name and nothing copied from Cocoon
  - [x] Compare each screen side by side with the public screenshots
  - [x] Measure startup, memory and idle CPU again, and update the benchmarks

- [x] **10. Library and layout**
  - [x] Folders, shortcuts and multi-select
  - [x] Saved layout for each zoom level, and Page Mode
  - [x] Carousel
  - [x] Cover Flow
  - [x] Cocoon-style widgets: clock, recent, last played, playtime, random game and picture (music player moved to step 14, Picnic to step 12)
  - [x] Native Android widgets
  - [x] All apps: a drawer with letters, search, pinned and hidden apps, and apps on the home screen (opened on the Duo; pinning and hiding are covered by the logic tests)
  - [x] Mark games as finished, and sort by newest or console

- [ ] **11. Built for the Retroid Pocket Duo** (only 120 Hz is left)
  - [x] Use both screens: games on one, details and controls on the other
  - [x] Lay out the top screen for 1920x1080 and the bottom for 1280x960, at readable sizes
  - [x] Library on the bottom screen by default and the selected game on the top one, with a setting to trade places
  - [x] A look close to both Cocoon and iiSU on the two screens, drawn from scratch
  - [x] Simpler controls: tabs you can reach with the D-pad, pages that turn at the edge, button labels on screen, and an A/B swap
  - [x] Our own menu sounds, with a way to turn them off
  - [x] Second pass on the look, compared with the real Cocoon on the Duo: a white dock with sticker icons, a moving gradient ring, the selected game filling the top screen, and its facts, pictures and playtime on Select
  - [x] Stickers (Trazo, MIT): a book of them for games, plus ones for favourites, most played and ten hours, and seasonal ones by the clock
  - [x] A buddy whose face follows what you do (Winkfold faces, MIT, playing the animations made for them), with a way to turn it off
  - [x] Motion that feels alive: a selection ring that glides in about 0.2 seconds, icons that nod when selected, drifting top-screen art for our own tiles, scenes that melt into each other, and a buddy that hops and changes its face (timed against the real Cocoon on the Duo). It goes on for as long as the app is on screen, and stops when the app is hidden, the screen is off, or Android is set to remove animations
  - [x] A dock that says what each button does: sections between L1 and R1, search and menu on their own card, and X and Y named in the corners
  - [x] Both screens come back when the app is reopened after Home sent only one of them away (checked on the Duo)
  - [x] A keyboard on the bottom screen that filters games while you type
  - [x] Moving, resizing and sorting on X, and a question before anything is deleted or reset
  - [x] Pick a games folder on a memory card (tested with a virtual card)
  - [x] Now Playing on the free screen while a game runs
  - [x] Launch each game on the right screen, including dual-screen DS and 3DS emulators (tested with stand-ins; real ones in step 15)
  - [x] Buttons, sticks and touch on both screens (tested with a virtual pad; the real buttons in step 15)
  - [x] Handle sleep and wake (closing the real lid is in step 15)
  - [x] No drawing when nothing moves
  - [ ] Smooth at 120 Hz while moving (measured on the Duo over about 2 seconds of moving: 98% of frames on time below and 97% above, with the slowest at 33 ms. A longer measurement is still to do)
  - [x] Compare everything with Cocoon 3.13 itself: buttons, look, settings and online features
  - [x] Cocoon's button layout: friends and quick settings on L1 and R1, page turning on L2 and R2, swapping screens on X, tile size on L3, and arranging by holding A with an undo. The earlier layout is a setting (tested in the emulator; the triggers and holding A still need a try on the Duo's own buttons)
  - [x] Volume for sounds and music, vibration, a search through the settings, and backups that can be restored (search and backups tested in the emulator; the volumes and vibration need a try on the Duo)
  - [x] Shared sizes, softer panels and motion timed like Cocoon's on every screen
  - [x] Swipes through menus and lists, and touch buttons on the keyboard
  - [x] Tune the build for the Duo's processor and Android 16 (tried two other builds on the Duo; neither was measurably faster, so the standard one stays)
  - [x] Test on an emulator set up with two screens of these sizes
  - [ ] ~~Docked and external display layouts~~ (dropped: only the Duo's own screens matter)

- [x] **12. Game info and activity**
  - [x] Screenshots, from Cocoon's own folder or a scraper's
  - [x] Video: a little telly on the top screen plays a game's video when the selection rests on it, silent unless you ask for sound. Videos come from a scraper, or from a recording of your own (checked on the Duo)
  - [x] Activity log with weekly graph
  - [x] Picnic-style screenshot organiser, with its widget: the Scrapbook files screenshots and recordings by the game that was running, and takes stickers, captions and favourites (checked on the Duo)

- [ ] **13. Online features** (likely to need your API keys or logins)
  - [x] Cover downloads from libretro (no login needed)
  - [x] Look games up, one or all, with a pinboard to choose another picture and a way to fix a wrong match. Libretro and Wikipedia need no login (stories found for all three games on the Duo, and a cover swapped and put back)
  - [x] Membership cards for the four sites that need a key, which are kept encrypted
  - [ ] Artwork and details from SteamGridDB and IGDB (built; checked with a stand-in, needs a real key)
  - [ ] ~~HowLongToBeat times~~ (dropped: the site forbids reading it with an app). Times from IGDB and RetroAchievements instead, with a link to HowLongToBeat (built; checked with a stand-in, needs a real key)
  - [ ] RetroAchievements and Steam achievements (built; checked with a stand-in, needs a real key)
  - [ ] Steam and RetroAchievements friends (built; checked with a stand-in, needs a real key)
  - [ ] ~~Discord friends~~ (dropped: Discord only gives them to registered apps through its own closed library, and Cocoon has removed them too)

- [x] **14. Themes and system controls**
  - [x] Themes from a file, with a wallpaper
  - [x] Icon, frame, sound and music packs, from the themes Cocoon has installed (opened with the three on the Duo; sound and music tested in the emulator)
  - [x] A way to browse and download themes: the Theme shop, from Silk Pod's public list (searched, downloaded, worn and removed on the Duo)
  - [x] Music player widget, for whatever app is playing (looked at on the Duo; controls tested in the emulator with a test player)
  - [x] Quick toggles for Wi-Fi, Bluetooth and Do Not Disturb, with volume and brightness. Android doesn't let apps switch Wi-Fi, so that opens Android's own panel (Do Not Disturb, volume and brightness switched in the emulator, all of it looked at on the Duo)

- [ ] **15. Test on a real Retroid Pocket Duo**
  - [ ] ~~Test on a single-screen device~~ (dropped: only the Duo matters)
  - [x] Install and open on both of its screens
  - [ ] Confirm screen sizes, refresh rates and button codes (sizes and rates done)
  - [ ] Close and open the lid, while browsing and during a game
  - [ ] Launch real games in real emulators on both screens (done for 3DS: Pokemon Ultra Sun and Ultra Moon, both `.cci`, start in Azahar and use both screens)
  - [ ] Measure real frame rates, startup, memory and battery use
