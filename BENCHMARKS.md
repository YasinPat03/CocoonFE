# Benchmarks

Measured on 28 December 2026 on one Windows 11 PC. Every comparison alternated between the two versions.

## App: Cocoon 3.13 and BloodyCocoon

Cocoon's app is closed source, so this compares its official APK (`beta-3.13`) with a different app that does less. It isn't the same program in two languages.

Both ran in an Android 14 emulator (x86_64, 4 cores, 4 GB, 1920x1080) with the same test library. Both were fully compiled first (`cmd package compile -m speed`).

| | Cocoon 3.13 | BloodyCocoon | Difference |
|---|---:|---:|---:|
| APK size | 218.5 MB | 3.0 MB | 72x smaller |
| Cold start until the games are visible (median of 6) | 7.87 s | 1.64 s | 4.8x faster |
| Cold start until Android's first frame (median of 9) | 963 ms | 720 ms | 1.3x faster, noisy |
| Memory on the home screen (PSS, median of 3) | 159.7 MB | 78.3 MB | 2.0x less |
| CPU on the home screen while the background moves (median of 3) | 120% of a core | 6% | 20x less |
| CPU once the device has been left alone for 12 seconds (median of 3, before motion went on for good) | 120% of a core | 0% | |

What to know before quoting these:

- **The emulator draws in software.** Cocoon's home screen redraws all the time, while ours moves its background ten times a second and stops when nobody touches it. Drawing in software makes Cocoon look slower and busier than on a real handheld. Expect smaller gaps there. The figures from real hardware are in the next section.
- **Cocoon ran native code, ours ran translated ARM code.** That counts against ours.
- **Much of the size is content and features.** Cocoon's APK holds four processor types, music, video, fonts and a Discord library. Ours is 64-bit ARM only.
- **"Games are visible"** comes from screen recordings: the time from the first change on screen to the coloured game tiles being in place. The range was 6.97-8.66 s for Cocoon and 1.37-1.80 s for ours.
- **First-frame times varied a lot:** 695-1493 ms for Cocoon and 666-818 ms for ours. Cocoon's first frame is blank.
- Our figures and both first-frame times are from after the restyle. Cocoon's other figures are from an earlier session on the same emulator.
- Cocoon found 20 of the test games and ours 23, because ours also accepts a folder named "Game Boy".

With 3,000 more games, before the restyle, ours took 543 ms to its first frame and used 76 MB (one run).

## BloodyCocoon on a Retroid Pocket Duo

Measured on the device itself, with both screens on at 60 Hz. The first four rows are from before it had access to any games, so expect higher figures with a full library. Cocoon wasn't measured, so this isn't a comparison.

| | BloodyCocoon |
|---|---:|
| Cold start until Android's first frame (median of 10) | 273 ms, range 236-300 |
| Memory, both screens (PSS) | 88-103 MB |
| CPU while the background moves (8 seconds) | 3% of a core |
| CPU and frames drawn once left alone (20 seconds) | 0% and 0 |

After the library moved to the bottom screen, with a small library:

| | BloodyCocoon |
|---|---:|
| Cold start until Android's first frame (3 runs) | 219, 240 and 252 ms |
| Memory, both screens (PSS, one reading) | 83 MB |
| Library screen while moving around (12 presses, one run) | 213 frames, none dropped |
| CPU and frames drawn once left alone (8 seconds) | 0% and 0 |

After the second restyle (29 December 2026), with stickers, full-screen game art and themes, and the same small library:

| | BloodyCocoon |
|---|---:|
| Cold start until Android's first frame (median of 5) | 259 ms, range 223-277 |
| Memory, both screens (PSS, one reading) | 135 MB |
| Moving around (12 presses, one run, both screens) | 164 frames, none dropped |
| CPU and frames drawn once left alone (6 seconds) | about 0% and 0 |

After the animation pass (29 December 2026), with the same library:

| | BloodyCocoon |
|---|---:|
| Cold start until Android's first frame (median of 5) | 242 ms, range 232-254 |
| Memory, both screens (PSS, one reading) | 141 MB |
| Moving around (12 quick presses, one run, both screens) | 79 frames, none dropped |
| Both screens swaying after a press (5 seconds) | 606 frames, none dropped, 29% of one core |
| CPU and frames drawn once left alone (5 seconds) | about 0% and 0 |

Since then everything on screen keeps moving for as long as the app is visible, and the buddy's faces are drawn live from their shapes. Same Duo and library, one run each, both screens at 60 Hz:

| | BloodyCocoon |
|---|---:|
| Moving around (12 quick presses) | 102 frames, none dropped |
| Left alone, first 5 seconds | 604 frames, none dropped, 29% of one core |
| Left alone, 16 to 21 seconds after the last press | 604 frames, none dropped, 27% of one core |
| Screen off (5 seconds) | 10 ms of CPU |
| Memory, both screens (PSS, several readings) | 141-180 MB, not growing over 12 reopenings |

With the scrapbook, theme shop, quick settings and game videos (29 December 2026), on the same Duo with three games and nine test pictures. One run each, both screens at 60 Hz:

| | BloodyCocoon |
|---|---:|
| Scrolling 36 rows through the theme shop | 233 frames on each screen, none dropped |
| A game video playing on the top screen (5 seconds) | 44% of one core |
| Memory, both screens (PSS) after opening and closing the shop five times | 224-243 MB, not growing |
| Memory while scrolling through the shop | up to 284 MB |

In the version before that, about a third of the CPU time was the app's own code. The rest is what Android needs to show a new frame on each screen. With animations removed in Android's settings, nothing is drawn while nobody presses anything (checked in the emulator).

With the second restyle, memory went up by about 50 MB because both screens now hold much more artwork. The APK grew from 3.0 to 3.7 MB, and to 4.2 MB with the scrapbook and shop. The emulator figures in the section above are from before this restyle.

Whole-program optimisation (`--lto full`) and building for size (`--opt s`) gave the same startup time and CPU within the noise, so the standard build stays. 120 Hz and battery use haven't been measured yet.

In the emulator with two screens and the test library, the earlier layout used 80 MB, drew nothing at rest, and used under 10 ms of CPU a minute on the Now playing screen.

## Catalogue tools: Python, Ruby and Java against Blood

Here both versions do the same job and give the same output.

Linux (Docker, `hyperfine`, mean ± standard deviation):

| Job | Original | Blood | Faster |
|---|---:|---:|---:|
| Check all platforms | 561 ± 12 ms | 13.6 ± 0.4 ms | 41x |
| Build the catalogue | 164 ± 5 ms | 35.5 ± 1.5 ms | 4.6x |
| Check file patterns | 342 ± 14 ms | 0.76 ± 0.10 ms | 447x |
| Read the YAML files | 86 ± 4 ms | 2.65 ± 0.09 ms | 32x |

Windows (mean ± standard deviation):

| Job | Original | Blood | Faster |
|---|---:|---:|---:|
| Check all platforms | 1201 ± 12 ms | 31.5 ± 1.4 ms | 38x |
| Build the catalogue | 543 ± 13 ms | 50 ± 31 ms | 11x, noisy |
| Check file patterns | 453 ± 12 ms | 13.7 ± 0.4 ms | 33x |
| Read the YAML files | 262 ± 6 ms | 23.7 ± 0.8 ms | 11x |

Peak memory on Linux: checking fell from 108.0 MB (the largest of its processes) to 5.8 MB, and building from 27.0 MB to 5.0 MB.

- Most of the original time is Python, Ruby and Java starting up. These are short jobs, so that is most of what a person waits for, but the gap would shrink on long-running work.
- About 24 ms of Blood's build time is waiting for the disk. It forces each file to disk before replacing the old one, which the original doesn't do.

## How the tools were compared

- The built catalogue, manifest and save rules are byte-identical to the ones upstream publishes.
- 40,000 random file patterns: the same ones accepted and refused as Java 21, with the same messages. Java 17 words one message differently.
- 3,000 random YAML files: 2,963 read the same. The rest are the differences listed in the README.
- 300 corrupted platform files: the port never accepted one the original refuses.
