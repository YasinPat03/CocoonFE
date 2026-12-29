# BloodyCocoon roadmap

Rebuild CocoonFE in Blood: port the repo's tooling, then write our own Android
app that behaves like Cocoon, since Cocoon's app source isn't public.

**How to use this list:** tick a substep only once it is built and checked, and
tick a step's own box once all its substeps are ticked. If something is dropped,
strike it through and say why.

Last updated: 28 December 2026, 19:45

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

- [ ] **9. Library and layout**
  - [x] Folders, shortcuts and multi-select
  - [ ] Saved layout for each zoom level, and Page Mode
  - [x] Carousel
  - [ ] Cover Flow
  - [ ] Cocoon-style widgets
  - [ ] Native Android widgets

- [ ] **10. Dual screen and external displays**
  - [ ] Dual-screen layouts
  - [ ] Now Playing screen
  - [ ] Docked and external display layouts

- [ ] **11. Game info and activity**
  - [ ] Screenshots and video
  - [x] Activity log with weekly graph
  - [ ] Picnic-style screenshot organiser

- [ ] **12. Online features** (likely to need your API keys or logins)
  - [x] Cover downloads from libretro (no login needed)
  - [ ] Artwork and details from other sites
  - [ ] HowLongToBeat times
  - [ ] RetroAchievements and Steam achievements
  - [ ] Discord and Steam friends

- [ ] **13. Themes and system controls**
  - [x] Themes from a file, with a wallpaper
  - [ ] Icon, sound and music packs, and a way to browse themes
  - [ ] Quick toggles for Wi-Fi, Bluetooth and Do Not Disturb

- [ ] **14. Real hardware** (needs a handheld)
  - [ ] Test on a single-screen device
  - [ ] Test on a dual-screen device
  - [ ] Measure real frame rates and battery use
