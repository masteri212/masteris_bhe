# Changelog

## 1.1.0

For Minecraft 1.21.1, NeoForge 21.1.262 or newer. Needs Patchouli.

### Changes
- **Mass decides how steady the core is, and the bare minimum is shaky.** The core now holds steady at twice the
  ignition minimum (what the ignition minimum used to feel like). At the minimum, spin shakes it almost 3x as hard,
  being light costs up to 15% stability, and its stability flutters. Server config: `steadyMass`,
  `lightCoreInstability`; `maxSpinShake` now defaults to 4 (an existing config file keeps its old 2).
- **Failures underneath keep running.** A failure interrupted by a newer one no longer pauses: its timer keeps
  counting down, each one left running costs 10% stability, and one that runs out gets worse as it would on top (a
  stall or fault drives the reactor into pre-meltdown or takes 20 s off its countdown; a pre-meltdown starts the
  meltdown). Faults waiting underneath can be fixed while they wait. The console shows the one closest to running
  out, with its timer. Server config: `stackedFailureStability`, `unattendedFailurePenaltySeconds`.
- **Pre-meltdown and meltdown countdowns run at the reactor's pace**: the timer drops faster with low stability, ring
  stress, overspin, a breach, low mass and failures left running (up to 3x), slower while it's held steady (down to
  0.8x). A typical pre-meltdown runs at about 1.25x. Server config: `countdownMinRate`, `countdownMaxRate` (both 1 for fixed timers).
- **The black hole drains liquids** in its reach: water, lava, modded fluids and the water in waterlogged blocks,
  from the surface down, 1 mass per bucketful, in a stream of the liquid pulled into the horizon. Liquid that flows
  back into a spot it drained in the last 5 minutes (the sea refilling) is drained too, but boils off as steam for no
  mass, so the sea can't feed a reactor forever. Server config: `pullFluids`, `fluidMass`, `fluidRefillMemorySeconds`,
  `refillFluidMass`, `fluidMassPerMinute` (an optional cap, off by default).
- **The controls stay live in a meltdown.** Offset, laser, trim and SCRAM still work (they can't save it, but they
  set how fast it runs out), and the Reactor Ports keep pushing power.

### Added
- **Alarm mute** on the console (top right) and the old console panel. It silences the alarm until it's turned
  back on. Computers: `isAlarmMuted()`, `setAlarmMuted(bool)`.
- **Reactor Redstone Port**: place it within 32 blocks of a core and use it to pick a channel. It reads stability,
  stress, spin, resonance, wobble, mass, charge, countdown, state, alarm, alarm sounding, failures, unpowered
  stabilizers or breakers out as 0-15 on every side (for comparators, Create's Redstone Links and Nixie Tubes...),
  or takes redstone in to press VENT (pulse twice to fire the lance), SCRAM or the alarm mute. Also a computer
  peripheral.
- Computers: `getFailures()` (every failure going on, with its timer).

## 1.0.0

For Minecraft 1.21.1, NeoForge 21.1.262 or newer. Needs Patchouli.

### Changes
- **Unpowered stabilizers now drain stability all the way to 0** (into pre-meltdown), instead of bottoming out
  around 52%. Each unpowered stabilizer costs its share. For the first 30 seconds after ignition they run on the
  ignition charge. Without the axial stabilizers spin makes no power, so power them with the Bending Laser or RF
  fed in through a Reactor Port, or build the axials. Server config: `unpoweredStabilityLoss`,
  `stabilizerGraceSeconds`.
- **More mass steadies the spin more**, and now calms the disc's wobble too. Server config: `massSteadiness`,
  `minSpinShake`, `maxSpinShake`.
- The stabilizer beams run straight down their port to the inside of the ring before bending toward the core.
- Ring stress sounds like a pressure hiss instead of a metal groan.
- "Laid to Rest" goes to everyone near the Echo of the Core when its zone closes, not just whoever lands the last hit.

### Added
- Client config with volume sliders for the hum, alarms, consoles and effects (also in the mod's config screen).
- The console, its monitor and computers (`getUnpoweredStabilizers()`) show how many stabilizers are unpowered.

### Fixed
- The dark energy zone's wall turned black or vanished with Iris shader packs.
- The console and computers showed spin and the resonance band wrong past 32,767 rpm.
- Glows drawn in GUIs (Ponder scenes and the like) with shaders on could appear a frame late in the world.

## 0.1.0 (first release)

For Minecraft 1.21.1, NeoForge 21.1.262 or newer. Needs Patchouli.

### The reactor
- The Dark Energy Reactor: a 55 x 55 multiblock of a Reactor Core, a Containment Ring, four Stabilizers, optional
  Axial Stabilizers and a Venting Lance, run from a monitor-wall Control Console with buttons you press in the world.
- Finished pieces assemble into 3D models; break any block and they go back to blocks.
- Feed it mass (any block, Neutronium worth far more), charge it, ignite it.
- Power from spin (scales with the core's mass, needs both Axial Stabilizers) or from the Bending Laser, which
  fires RF round the black hole and gets more back, paid for in mass.
- Reactor Ports in the ring for power in and out, comparator output and computer control.
- The stabilizers run on the reactor's own power: 2,000 RF/t each.

### Failures
- Disc stalls, overspin, mass starvation, ignition and shutdown faults, desyncs, cracked lenses, singularity
  rebounds. Each has a skillful fix, a safe but costly fix and a countdown, and they stack.
- Pre-meltdown, then a two-phase meltdown. The Venting Lance is the way out; the alarm quiets down after 10 seconds
  of phase 2.
- A collapse leaves a crater and a Dark Energy Zone (whether it destroys blocks is a config option).

### Dark Energy Zones
- Low gravity, corrupted ground and mobs, Unstable Dark Ore, Drifters and Lensing Stalkers (which can't survive
  outside a zone).
- Stabilize the nodes to shrink a zone, and beat the Echo of the Core to close it.

### Research and the bomb
- Capture a tiny black hole and record reactor failures in the Research Chamber: the Recordings make the Venting
  Lance and the Axial Stabilizers.
- The Black Hole Bomb.

### The Event Horizon
- A dimension inside a black hole, reached through a Horizon Ring: floating islands, gravity and time that change
  with depth, Neutronium, Mass Shards, Graviton Wells, Hawking Cells.
- Spaghettifiers, Hawking Wisps and the Singularity boss.
- Nine kinds of ruins, from Swallowed Chunks to the Citadel.

### Everything else
- The Reactor Manual (Patchouli), given on first join, with multiblock previews to build over.
- Advancements for the whole progression, and every recipe unlocks in the recipe book.
- Common `c:` tags for Neutronium's ore, raw material, ingot and block.
- Optional support for CC: Tweaked (the `bhe_reactor` peripheral), JEI and Sable.
- Works with Iris shader packs: the glows and the Event Horizon's sky stay visible.
- Server config for almost every number. All of it is explained on the
  [wiki](https://github.com/masteri212/masteris_bhe/wiki).
