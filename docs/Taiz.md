# Taiz sector • Android 3.5

Open Mountain Cup → صبر. The first 2,400 m of the main road follow the smoothed OpenStreetMap centreline of طريق جبل صبر. The trial starts 15 m into it. The continuation and the other governorates remain procedural. Street furniture, shopfronts, building heights without level tags, side roads, the summit stop and towers are artistic approximations. This is a game, not a navigation or elevation survey.

Roads and footprints © OpenStreetMap contributors, ODbL 1.0, https://www.openstreetmap.org/copyright . The derived centreline and footprint database in TaizData.kt is available under the same license. Source extract https://download.geofabrik.de/asia/yemen.html . Ways 55283032, 117968726 and part of 55251920, traversed in reverse. Cairo Castle perimeter way 545346278. Elevations from Mapzen Terrain Tiles, https://github.com/tilezen/joerd/blob/master/docs/attribution.md , Skadi N13E044 on AWS, one arc second. Resampling the centreline at 5 m does not increase the terrain resolution.

Run the Taiz geographic survey workflow or reproduce its shell commands in the repository root. The importer uses local metre coordinates to clip features. The bake smooths horizontal geometry, bilinearly samples relief, smooths grade and limits steep samples for playability. Review the generated Kotlin diff before replacing the bundled offline data. Live extracts will change.

## Android 3.6 • صعود صبر الكبير

Choose كأس الجبال → الصعود for the separate 10.5 km stage. The timed section runs from metre 25 to 10,475. Its first section overlaps the short Sabir route. The original 22 km campaign retains its save coordinates. The long climb follows the above ways to the junction with 87173165, then continues along that way. The generated centreline in AscentData.kt is also available under ODbL 1.0, © OpenStreetMap contributors. The terrain uses the same Mapzen grid and attribution as above.

Run scripts/bake_ascent.py after extracting roads.json and dem.json. The 2,101 stations are resampled after smoothing the bends. Filtered elevations rise from about 1,300 to 2,510 metres with grade limited to 14.6 percent. Departures from the sampled grid reach roughly 30 metres on this extract. Hillside houses, barriers, vegetation, lane widths and traffic on this stage are simulated. No Google imagery is bundled. Run python3 art/fleet/build.py before local assembly to regenerate all car meshes.
