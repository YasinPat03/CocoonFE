# BloodyCocoon roadmap

Rebuild CocoonFE in Blood: port the repo's tooling, then write our own Android
app that behaves like Cocoon, since Cocoon's app source isn't public.

**How to use this list:** tick a substep only once it is built and checked, and
tick a step's own box once all its substeps are ticked. If something is dropped,
strike it through and say why.

Last updated: 28 December 2026, 20:19

## Target device: Retroid Pocket Duo, and nothing else

Published specs, to be confirmed on the device itself:

- **Top screen:** 5.5-inch OLED, 1920x1080 (16:9), 120 Hz
- **Bottom screen:** 4.5-inch OLED, 1280x960 (4:3); most sources say 120 Hz, one says 60 Hz
- **Chip:** Qualcomm Dragonwing Q-7790 (1x A720 2.6 GHz, 4x A720 2.4 GHz, 3x A520 1.8 GHz), Adreno 722
- **Memory and system:** 8 GB RAM, 128 GB storage, Android 16, 6,000 mAh battery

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

- [ ] **11. Built for the Retroid Pocket Duo** (next, after the current work)
  - [ ] Use both screens: games on one, details and controls on the other
  - [ ] Lay out the top screen for 1920x1080 and the bottom for 1280x960, at readable sizes
  - [ ] Now Playing on the free screen while a game runs
  - [ ] Launch each game on the right screen, including dual-screen DS and 3DS emulators
  - [ ] Built-in buttons, sticks and touch on both screens
  - [ ] Handle closing the lid, sleep and wake
  - [ ] Smooth at 120 Hz, dropping to no drawing when nothing moves
  - [ ] Tune the build for the Duo's processor and Android 16
  - [ ] Test on an emulator set up with two screens of these sizes
  - [ ] ~~Docked and external display layouts~~ (dropped: only the Duo's own screens matter)

- [ ] **12. Game info and activity**
  - [ ] Screenshots and video
  - [x] Activity log with weekly graph
  - [ ] Picnic-style screenshot organiser, with its widget

- [ ] **13. Online features** (likely to need your API keys or logins)
  - [x] Cover downloads from libretro (no login needed)
  - [ ] Artwork and details from other sites
  - [ ] HowLongToBeat times
  - [ ] RetroAchievements and Steam achievements
  - [ ] Discord and Steam friends

- [ ] **14. Themes and system controls**
  - [x] Themes from a file, with a wallpaper
  - [ ] Icon, sound and music packs, and a way to browse themes
  - [ ] Music player widget
  - [ ] Quick toggles for Wi-Fi, Bluetooth and Do Not Disturb

- [ ] **15. Test on a real Retroid Pocket Duo**
  - [ ] ~~Test on a single-screen device~~ (dropped: only the Duo matters)
  - [ ] Confirm screen sizes, refresh rates and button codes
  - [ ] Launch real games in real emulators on both screens
  - [ ] Measure real frame rates, startup, memory and battery use
