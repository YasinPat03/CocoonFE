# BloodyCocoon roadmap

Rebuild CocoonFE in Blood: port the repo's tooling, then write our own Android
app that behaves like Cocoon, since Cocoon's app source isn't public.

**How to use this list:** tick a substep only once it is built and checked, and
tick a step's own box once all its substeps are ticked. If something is dropped,
strike it through and say why.

Last updated: 28 December 2026, 18:55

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

- [ ] **4. App logic**
  - [x] Split the app into `app/core` (logic) and `app/shell` (Android)
  - [ ] Read the platform catalogue
  - [ ] Scan game folders, clean up titles and read tags
  - [ ] Build the launch request for each emulator
  - [ ] Save and restore settings, layout and playtime
  - [ ] Navigation and app state
  - [ ] Read game details from `gamelist.xml`
  - [ ] All logic tests pass

- [ ] **5. Interface**
  - [ ] Home screen and game grid
  - [ ] Game artwork
  - [ ] Controller and touch input
  - [ ] Game details screen
  - [ ] Search
  - [ ] Settings
  - [ ] Light and dark themes

- [ ] **6. Android integration**
  - [ ] Choose game folders and get storage access
  - [ ] Find installed emulators and launch a game
  - [ ] Track playtime when returning from a game
  - [ ] Set as the home app

- [ ] **7. Test and measure**
  - [ ] Run through every screen in the emulator
  - [ ] Fix the problems found
  - [ ] Benchmark the app against Cocoon: size, startup and memory
  - [ ] Write up all benchmarks, including the tools

- [ ] **8. Wrap up the first version**
  - [ ] Update the README and build instructions
  - [ ] Commit everything
  - [ ] Push to the fork

## Part 2: Matching Cocoon's features

- [ ] **9. Library and layout**
  - [ ] Folders, shortcuts and multi-select
  - [ ] Saved layout for each zoom level, and Page Mode
  - [ ] Carousel and Cover Flow
  - [ ] Cocoon-style widgets
  - [ ] Native Android widgets

- [ ] **10. Dual screen and external displays**
  - [ ] Dual-screen layouts
  - [ ] Now Playing screen
  - [ ] Docked and external display layouts

- [ ] **11. Game info and activity**
  - [ ] Screenshots and video
  - [ ] Activity log with weekly graph
  - [ ] Picnic-style screenshot organiser

- [ ] **12. Online features** (likely to need your API keys or logins)
  - [ ] Artwork and details scraping
  - [ ] HowLongToBeat times
  - [ ] RetroAchievements and Steam achievements
  - [ ] Discord and Steam friends

- [ ] **13. Themes and system controls**
  - [ ] Installable themes and asset packs
  - [ ] Quick toggles for Wi-Fi, Bluetooth and Do Not Disturb

- [ ] **14. Real hardware** (needs a handheld)
  - [ ] Test on a single-screen device
  - [ ] Test on a dual-screen device
  - [ ] Measure real frame rates and battery use
