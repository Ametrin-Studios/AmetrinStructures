## 0.5.1-beta
- `ReplaceBlockProcessor` can pick from several weighted replacements, and `chance` defaults to 1
- `ReplaceBlockProcessor.replace(...)` builder, replaces the constructors and `ReplaceBlockProcessor.Condition`
- `/ametrin structures spread` now takes a structure set and reports each of its structures separately. Use `spread structure <structure|#tag>` for individual structures.
- `/ametrin structures spread all` and `spread namespace <namespace>` report  nearby structures

## 0.5.0-beta
- template link block, which pushes and pulls a structure template between a world and the project's resources without overwriting newer changes
- (26.4+) remove the `ametrin_structures:ground_check` filter
- (26.4+) jigsaw layouts follow the `corner_constraint` of pool elements, set with `cornerConstraint(...)` in `JigsawPools`

## 0.4.3-beta
- new fixture textures
- fix default placement salts. Set `.salt(...)` to keep your existing values.
- client config to turn off the completions in structure block and jigsaw screens
- `/ametrin structures check` now flags empty fixtures
- fix `RemoveUnsupportedProcessor` removing supported sides on rotated or mirrored pieces
- (26.3+) fix `RemoveUnsupportedProcessor` removing supported sides at chunk borders in modular and jigsaw structures
- fix backtracking jigsaw layouts sometimes deciding a jigsaw twice
- fix the fixture screen cutting off values longer than 512 characters
- invalid `becomes` text in the fixture screen keeps the saved state instead of clearing it
- only operators in creative mode can place fixtures

## 0.4.2-beta
- defer fixture loot rolls until after the chunk finished generating
  - prevents a crash with mods that add loot modifiers to such loot tables
  - allows authors to use chunk aware loot functions in fill_container and entity fixtures
- expose `PieceSources.createPiece` to authors

## 0.4.1-beta
- (26.1+) TerrainBox.none() to disable terrain adjustment for specific pieces
- the start piece of a jigsaw layout now stands on the start height instead of sinking one block. Set y offset to -1 on the jigsaw to keep the old behavior.

## 0.4.0-beta
- simple structures are now modular structures: `ModularStructure`, `modular(...)`, `registerModular(...)`, `ametrin_structures:modular` and the piece type `modular_element`.
- `extended_jigsaw` structures are removed, modular structures grow jigsaw layouts with the `ametrin_structures:jigsaw` piece source instead
- `ametrin_structures:conditional` pool elements limit how often (`min_count`, `soft_min_count`, `max_count`), how deep (`min_depth`, `max_depth`) and where (`filters`) an element appears in a jigsaw layout.
- `fill_container` fixtures need a `block` and no longer accept blocks that take a loot table, use `loot_container` for those
- jigsaw blocks show their pool above them, toggled by the `jigsaw_name_tags` client config
- `HeightMode.CENTER`
- `ModularStructurePiece.create(...)` to use them in custom structures
- `ametrin_structures:repeated` pool element
- the terrain box moved on the structure piece
- (26.3) requires NeoForge 26.3.0.111 or later
- (26.1) requires NeoForge 26.1.2.129 or later
- (1.21.1) requires NeoForge 21.1.253 or later

## 0.3.2-beta
- `ConditionalProcessor` (only applies if all `NeoForgeCondition`s are true)
- `archeology` fixtures only accept brushable blocks
- improved `ametrin loot_stats` command
- `ametrin structures pieces` command
- `ametrin structures gallery` command
- `extend` fixture replaces `extend_down` and can grow up or down

## 0.3.1-beta
- `excluded_dimenstion` structure set data map
- `ametrin loot_stats` command

## 0.3.0-beta
- simplify the various `StructureBuilder`s
- jigsaw size as an `IntProvider`
- per structure processors for jigsaw structures
- `RemoveUnsupportedProcessor`
- renamed `HeightMode` types
- added `HeightMode.HIGHEST_CORNER`
- `HeightMode` is now specified by the `HeightAnchor` and not the structure
- Foam blocks placed by players no longer replace replaceable blocks
- Check biomes in the origin column before sampling terrain height
- `onlyWhenPickedFirst()` keeps a structure from being tried as a fallback
- show pool completions in jigsaw blocks

## 0.2.0-beta
- `EvenSpreadPlacement`, now the default placement
- `/ametrin structures spread placement` and `spread set <set> placement` to try placements without datagen
- `StructureBootstrap` replaces `DeferredStructureRegister`. It's datagen only and no longer registers structure or piece types
- filters on custom structures, through a factory that takes `ExtendedStructureSettings`
- `ExtendedTemplateStructurePiece` handles the terrain box and terrain adaptation
- `SimpleStructure.builder(id)` and getters on `SimpleStructure` and `ExtendedJigsawStructure`
- placement builders can be shared between sets
- update surrounding block shapes when executing a fixture
- split `SpawnDataBuilder` into `EntityDataBuilder`
- `SpawnDataBuilder.spawnRules`

## 0.1.0-beta
- initial release
- foam
- fixtures
- spawner profiles
- simple structure
- extended jigsaw structure