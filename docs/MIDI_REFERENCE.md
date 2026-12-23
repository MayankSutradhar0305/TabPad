# TabPad MIDI Reference

Every mapping below matches the actual implementation in `core/` and `app/`.

---

## 1. Pad Banks (`PADS` Surface)

- **Default Channel:** Channel `10` (configurable per preset or per pad `1..16`).
- **Grid Indexing:** `Pad 1` = bottom-left (`index 0`), `Pad 16` = top-right (`index 15`).
- **Octave Shift:** `-4` to `+4` octaves (`±48` semitones, clamped `0..127`).

### Default Bank Note Ranges
| Bank | Base Note | MIDI Note Range | Default Labels |
| :--- | :---: | :---: | :--- |
| **Bank A** | `36` (`C2`) | `36–51` | `KICK`, `SNARE`, `CLAP`, `RIM`, `HAT C`, `HAT O`, `TOM L`, `TOM H`, `CRASH`, `RIDE`, `SHAKER`, `COWBELL`, `PERC 1`, `PERC 2`, `FX 1`, `FX 2` |
| **Bank B** | `52` (`E3`) | `52–67` | `808`, `SUB`, `BASS`, `PLUCK`, `STAB`, `CHORD`, `PAD`, `LEAD`, `ARP`, `VOX`, `CHOP`, `RISER`, `IMPACT`, `NOISE`, `SWEEP`, `DROP` |
| **Bank C** | `68` (`G#4`) | `68–83` | `LOOP 1` .. `LOOP 16` |
| **Bank D** | `84` (`C6`) | `84–99` | `FX 1` .. `FX 16` |

### Built-in Preset: `Sitala Clean 808`
- **Bank A (`36–51`):** Maps 1:1 to Decomposer Sitala strips 1–16 (`KICK` .. `RIMSHOT`).
- **Bank B (`36–51`):** Rearranges the same 16 drum notes into a two-handed finger-drumming layout.
- **Mixer Fader Labels:** `SHAPE`, `TUNING`, `VOLUME`, `COMP`, `TONE`, `PAN`, `SITALA FX`, `TRACK 11`.

### Default Preset & Restoring Defaults
- **Built-in Presets:** `Default` (`Bank A` = `36–51`, `Bank B` = `52–67`, `Bank C` = `68–83`, `Bank D` = `84–99`, Pad Ch `10`, Control Ch `1`, Fixed Vel `100`) and `Sitala Clean 808` (`Bank A/B` = `36–51`, Fixed Vel `105`).
- **Restore Defaults:** Open the preset/panel editor and tap **RESET** (`TabPadPreset.factoryDefaultPanel`) to revert pad notes, channels, labels, and fader mappings back to factory values (with single-step **UNDO** available via `PanelUndoHistory`).

### Velocity & Aftertouch
- **Velocity Modes:** `FIXED` (default `100`; `105` in Sitala preset), `FULL 127`, `POSITION` (vertical pad height, invertible), `SIZE (EXP)` (touch contact size calibrated by 40-tap wizard), `S PEN` (stylus pressure), `16 LEVELS` (pads 1–16 mapped to increasing velocities up to `127`).
- **Aftertouch:** `Off`, `Poly Aftertouch` (`0xA0`), or `Channel Pressure` (`0xD0`).
- **Trigger Modes:** `MOMENTARY` or `LATCH` (toggle Note On/Off per tap).

### Note Repeat
- **Divisions:** `1/4`, `1/8`, `1/16`, `1/32` plus Triplet (`1/4T`..`1/32T`).
- **BPM Range:** `20.0–300.0 BPM` (`MANUAL`, `TAP`, or `REAPER CLOCK` synced to MIDI `0xF8` 24 PPQN).

---

## 2. Isomorphic Keys (`KEYS` Surface)

- **Channel:** Uses the preset's control/melodic channel (`faderChannel`, default **Channel `1`**).
- **Grid:** `8 columns x 5 rows` (`40` cells).
- **Scales:** `MAJOR` (row step 3 deg), `MINOR` (3), `DORIAN` (3), `HARM MIN` (3), `PENTATONIC` (2), `BLUES` (2), `CHROMATIC` (5 semitones per row).
- **Chord Modes:** `SINGLE` (1 note), `TRIAD` (3 notes), `7TH` (4 notes).
- **Hold:** Latches pressed notes/chords until toggled off.

---

## 3. Mixer & DAW Transport (`MIX` & Top Bar)

| Control | MIDI Message | Default Channel | Values |
| :--- | :--- | :---: | :--- |
| **Track Faders 1–8 (7-bit)** | `CC 20–27` | `1` (`faderChannel`) | `0–127` |
| **Track Faders 1–8 (14-bit)** | MSB `CC 20–27`, LSB `CC 52–59` | `1` (`faderChannel`) | `0–16383` split into 7-bit MSB/LSB |
| **Mute (`M`) Buttons 1–8** | `CC 20–27` | `2` | `127` (on) / `0` (off) |
| **Solo (`S`) Buttons 1–8** | `CC 20–27` | `3` | `127` (on) / `0` (off) |
| **Record Arm (`R`) 1–8** | `CC 20–27` | `4` | `127` (on) / `0` (off) |
| **Play / Stop / Record** | `CC 102` / `CC 103` / `CC 104` | `1` (`faderChannel`) | `127` (press) / `0` (release) |
| **Loop / Metronome** | `CC 105` / `CC 106` | `1` (`faderChannel`) | `127` (press) / `0` (release) |
| **Undo / Redo** | `CC 107` / `CC 108` | `1` (`faderChannel`) | `127` (press) -> `0` (release) |
| **Prev Marker / Next Marker** | `CC 109` / `CC 110` | `1` (`faderChannel`) | `127` (press) -> `0` (release) |

---

## 4. XY Pad, Ribbons & Panic

| Control | MIDI Message | Default Channel | Notes |
| :--- | :--- | :---: | :--- |
| **XY Pad — X Axis** | `CC 74` (configurable) | `1` (`faderChannel`) | `0–127` (`64` when Spring-to-Center releases) |
| **XY Pad — Y Axis** | `CC 71` (configurable) | `1` (`faderChannel`) | `0–127` (`64` when Spring-to-Center releases) |
| **Pitch Bend Ribbon** | `0xE0` Pitch Bend (14-bit) | `1` (`faderChannel`) | `0–16383`, springs to `8192` on release |
| **Mod Wheel Ribbon** | `CC 1` (configurable) | `1` (`faderChannel`) | `0–127` |
| **PANIC Button** | `CC 120` (`0`) + `CC 123` (`0`) | **All `1–16`** | Clears active repeat slots and releases stuck notes |
