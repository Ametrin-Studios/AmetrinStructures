# Debugging structures

## Spread report

```
/ametrin structures spread <structure_set> [radius] [color] [rejected [all]]
/ametrin structures spread structure <structure|#tag> [radius] [color] [rejected [all]]
/ametrin structures spread namespace <namespace> [radius] [color] [rejected [all]]
/ametrin structures spread all [radius] [color] [rejected [all]]
```

Reports where the structures of a set would generate around you and why they don't generate in other spots. It doesn't generate anything. It needs operator permissions.

- `structure`, `namespace` and `all` report on every set that has one of those structures, but only count the structures you asked for. The others in the set can still take their spots.
- If that's more than one set, you get a line per set with how many of its candidate chunks generate. Click it for the set's own report.
- `radius` is in chunks, defaults to 128, or 32 for `all` and `namespace`, and goes up to 16384. The report stops after the nearest 1000 structures of each set, so a large radius is only slow when there are many sets or the structures are rare.
- A set's report shows how many candidate chunks its placement picked and how many of them generate, the average and smallest distance between spots, and the nearest spot.
- For each structure it shows how many spots it got, the reasons it didn't get the others, and the start heights with where the lowest and highest spots are. The spots and the reasons add up to the candidate chunks, so a chunk where nothing generates counts once for every structure.
- It also times each structure: the total time and the time per try to find spots and build pieces. For this library's structures, the time is split into the biome pre-check, creating the pieces, finding the start height and each filter. The first report after starting the game also loads templates and warms up the JVM, so run it twice before you trust the numbers. Placing blocks isn't timed, because the report doesn't place anything.
- This library's modular structures, and other `ExtendedStructure`s, give specific reasons: wrong biome, empty start height range, which filter failed, another structure in the same set taking the spot, or another structure being picked first for one with `onlyWhenPickedFirst()`. Other structures can only say they found no spot.

To tune filters, change a value, run datagen, reopen the world and run the report again. The report doesn't depend on which chunks exist, so you can keep using the same world.

### Trying placements

```
/ametrin structures spread <structure_set> placement <placement> [radius] [color] [rejected [all]]
/ametrin structures spread placement <placement> [radius] [color]
```

Try a placement without running datagen or reopening the world. `<placement>` is the `placement` of a structure set written as SNBT, e.g. `{type:"ametrin_structures:even_spread",salt:1,min_distance:20}`.

- `<structure_set> placement` reports the set like above, but with this placement. Press Tab to fill in the set's current placement and edit it.
- `placement` only reports which chunks the placement picks, no matter what would generate there: how many, their spacing and the nearest one. It's fast even for large radii. Its waypoints and visits are the picked chunks.
- Each run gets a number and keeps the waypoints of earlier runs, in a random color unless you pass `color`. That way you can compare placements on the map. `rejected` still replaces all waypoints, and `spread clear` resets the numbering.
- Concentric rings are computed when the world loads, so they can't be tried this way.

### Visiting spots

```
/ametrin structures visit next|previous|<number>
```

Teleports you through the spots of your last report, nearest first.

### Map waypoints

With [Xaero's Minimap](https://modrinth.com/mod/xaeros-minimap) installed, the spots also appear as waypoints, named after the structure at each spot. They use `color`, or a color based on the reported id. For `all` and `namespace`, each structure gets the color it has in its own report, so some can share one. Reports for different structures, tags or sets stay on the map together, so you can compare them.

- `rejected` adds the failed spots inside the structure's biomes as gray waypoints, named after the structure and the reason. In a set with several structures, each spot shows only one of them, preferably one whose biome is there. `rejected all` adds every failed spot.
- Both remove all earlier waypoints first, so the gray spots don't get mixed up with another report's.
- `/ametrin structures spread clear` removes all of them.

## Checking structures

```
/ametrin structures check [namespace]
```

Checks every structure, or the ones in a namespace, for mistakes that would otherwise just show up as missing parts:

- templates that don't exist
- jigsaws that name a pool that doesn't exist or is empty, or that no jigsaw in their pool can connect to, because none has the target name or all of them face the wrong way
- a start jigsaw name that no template in the start pool has
- conditional elements in vanilla jigsaw structures, which ignore their conditions
- loot tables that containers in templates use but that don't exist
- fixtures in templates, and the presets they use, that can't be read or that use something that doesn't exist, like a loot table, preset, spawner profile or entity
- fixtures in templates that have no alternatives, or only `empty` ones not marked for post-processing
- fixtures in templates with an offset of more than 16 blocks along an axis

It checks modular and jigsaw structures and tells you how many of other types it skipped. Chat shows the first 50 problems, and the log has all of them.

A jigsaw that other pieces attach to isn't checked, because the attached piece replaces it. This skips the many vanilla jigsaws that point back to where they came from.

## Trying layouts

These lay out a structure at random seeds where you stand. They ignore the biome, the filters and `onlyWhenPickedFirst()`, so you see how the structure assembles, not where it generates.

```
/ametrin structures pieces <structure> [layouts]
```

Lays out the structure 100 times, or `layouts` times up to 1000, without placing anything.

- It shows how many pieces a layout has, its average and largest size, and how often each template appears, rarest first.
- Hover over a template to see how many of it a layout has and how many jigsaws deep it sits, counted from the start piece.
- Hover over the open jigsaws line to see which pools jigsaws pointed into that nothing attached to, for example because the structure reached its size. Jigsaws into `minecraft:empty` aren't counted, since they aren't meant to connect.

```
/ametrin structures gallery <structure> [count]
```

Places 9 layouts, or `count` up to 100, in a grid next to you, each in a cell as big as the biggest layout, with a gap of a quarter of its size, at least 8 blocks. Only do this in a throw-away test world.

## Loot tables

```
/ametrin loot_stats table <loot_table> [samples]
```

Rolls a loot table 10,000 times, or `samples` times, as if you opened a chest where you stand. Your luck counts, e.g. from the Luck effect. The table can also be inline JSON, like for `/loot`.

- For each item it shows how many a chest has on average and how many chests have at least one. Hover an item for the fewest and most seen in one chest.
- Only the 10 rarest items are listed. Click `[+N more]` for the rest.
- `[copy]` copies the whole report as tab-separated values, e.g. to paste into a spreadsheet.
- The counts are what the table produces. A real chest can hold fewer when the items don't fit.

```
/ametrin loot_stats structure <structure|#tag> [radius] [layouts]
```

Does the same for all chests of a structure. It lays out the structure at the nearest 100 spots, or `layouts` spots, where it would generate within 128 chunks, or `radius` chunks, up to 16384, and shows the items per structure.

- Hover the loot sources line to see how often each loot table, armor stand and item frame appears per structure.
- A structure tag, like `#minecraft:village`, counts all its structures together, as they come up around you, and lists how many layouts each one contributed.
- Containers with a loot table count, and so do loot container and fill container fixtures, drawn like generation would draw them. Armor stands and item frames count with everything they hold, including entity fixtures and their equipment tables.
- Suspicious blocks, vaults, spawners and mobs aren't counted.

The structure isn't placed, so processors that would remove or replace a chest don't, and fixture conditions are checked at the marker. Only template pieces are read. Pieces that place their contents in code, like most vanilla structures from before jigsaws, and data markers, which the piece turns into a chest in code, like a shipwreck's, can't be read, so the report says how many there are.

```
/ametrin loot_stats template <template> [samples]
```

Does the same for a single template, placed where you stand without rotation. Its fixtures are drawn anew for each of the 1,000 samples, or `samples`, so the report shows the items per template. What it counts and leaves out is the same as for a structure.

## Debug logging

Some details are only logged at debug level, like loot that didn't fit into a container or why a fixture value wasn't accepted. The run configurations from NeoForge's mod template log at that level.
