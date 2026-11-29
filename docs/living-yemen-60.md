# SAYYARATI 6.0 — Living Yemen / development preview

Baseline: `40d56e55237549d52e52b3c9d4e606a66f388057` (5.2 preview 67, all eight CI jobs passed).
No unrelated branch or stable application ID is changed.

## Implemented in this checkpoint

- 34 playable vehicles, including 15 original new designs, 68 distinct generated body mesh LOD files,
  individual powertrain curves and ratios, engine audio profiles, additional cabin and greenhouse profiles.
  The existing LC79-inspired الشاص 2024 is granted on new and existing saves, with no coin charge.
- 27.2 km main spline (5.2 km extension), 17 scenic branches (about 9.53 km in longitudinal/lateral
  coordinates). 18 named hubs including التربة، سيئون، لحج، المضاربة ورأس العارة، المكلا. New signal and service points.
- Complete exact junction endpoints, overlapping street connectivity, route reattempt on blockage,
  bounded off-road path search, protected traffic spawning and one pedestrian crossing per signal cycle.
- Schedules and visual activity for original market stalls with varied goods, vendors, shoppers,
  carrying bags, canopy variants and closed shutters. Traffic density is adjustable and persists in HUD settings.
- New gold/blue-green UI, adaptive vector launcher icon, Arabic menu names, trip history entry and about dialog.
  Garage zoom and live interior inspection; additional bumper, front-wheel and side cameras.
- Keep package ID and Room schema of the 5.2 preview; versionCode 22 (preview.3), minSdk 26, ARM64 journeys build.
  Newly created profiles, existing Room saves and imported portable backups retain existing ownership and progress.
- Preview.2: independent touch/controller inputs, disconnect handling, gamepad buttons, spring-centering slider and adjustable pedals.
  Additional named storefront signs and opening hours, collision-aware market stands and navigable parking bays; traffic loads around the chosen city.
  `art/fleet/glb.py` exports and imports static GLB 2.0 geometry and validates buffer ranges, UVs and normals. Texture-map and animation pipelines remain separate work.
- Preview.3: limit movement using actual traffic footprint clearance, reject new player/traffic overlaps,
  avoid obstructed exterior camera booms, and synchronize screenshot probes with completed renderer frames.
  Controllers use the public Android key-down/key-up callbacks.
  Traffic rendering uses the same original fleet shell assets and curved material-separated greenhouse profiles rather than generic box bodies.

## Verification required before calling this a completed release

1. Verify every mesh and Kotlin unit test, assemble and lint the ARM64 variant, validate ZIP alignment and native library.
2. Verify certificate SHA-256 and application ID against 5.2 preview 67; no temporary key for a public preview.
3. Run touch driving and cockpit tests on API 26 and API 30, migration, journeys, benchmark and soak in CI.
4. Inspect on a real ARM64 phone including sustained driving, market visuals, HUD, new fleet and garage cameras.
5. Stable production signing must use the original `com.masalik.yemen` key, not the preview key.

## Limitations / next development gates

Roads and architecture are fictional Yemen-inspired environments, not surveying-grade OpenStreetMap geometry.
The 150 km objective is still a roadmap; road length above excludes duplicate lanes, and the branch measure is local-coordinate length.
Models use original procedural meshes and curated physical approximations, not licensed manufacturer meshes or photogrammetry.
Pedestrian animations are articulated procedural poses and schedules, not motion capture or full navmesh/skeletal crowds.
The garage previews real rendered cabins, but does not have properly hinged interactive doors yet.
Further work includes open commercial interiors, richer urban asset sets and road/terrain textures, full glTF PBR content,
more robust junction/overtaking behavior, pedestrian and traffic interaction testing, and device-specific performance tuning.
Existing dynamic weather, day/night, signals, walk animations, mirror rendering, control customization, journeys, save migration,
physics and offline architecture remain in place. Do not represent this development milestone as a photoreal or final AAA game.

برمجة وتطوير معتز العلقمي – تعز – اليمن – 2026م
