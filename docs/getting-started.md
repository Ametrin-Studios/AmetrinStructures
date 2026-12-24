# Getting started

This guide takes you from an empty mod to a structure generating in the world. It assumes you know what structure templates are and how NeoForge datagen works.

## 1. Add the dependency

Add the Ametrin Studios maven and the library to your `build.gradle`:

```gradle
repositories {
    maven {
        name "Ametrin Studios Maven"
        url "https://github.com/Ametrin-Studios/maven/raw/main/"
    }
}

dependencies {
    implementation "com.ametrin.structures:ametrin_structures-${minecraft_version}:${ametrin_structures_version}"
}
```

Declare the dependency in `neoforge.mods.toml`. Ametrin Structures has to load before your mod:

```toml
[[dependencies.examplemod]]
modId = "ametrin_structures"
type = "required"
versionRange = "[0.4.0,)"
ordering = "AFTER"
side = "BOTH"
```

## 2. Build the template

Air in a template is treated as structure void, so the structure blends into the terrain around it. Before you save, fill every space that should stay air, like rooms and hallways, with foam from the operator items tab. Foam turns into air when the structure generates.

Placing foam while sneaking fills the space around it. How it spreads depends on the foam item and its tooltip explains it. Interior Foam is what you want most of the time. To remove a blob of foam use an amethyst shard on it in creative mode.

To place loot, mobs or spawners, use [fixtures](fixtures.md).

### Managing templates

Use template links to get templates into your project and to edit them later. A link connects a build in your world with its template in the project's resources and shows when they differ. It remembers which version your build is based on, so it can tell your changes from changes to the resources.

Template Links are in the operator items tab. There are three ways to start:

- **A new build:** place a link next to it, enter a template name like `examplemod:ruined_tower` and the offset and size of the build, then push.
- **A template from the resources:** place a link, enter the template name and pull it into an empty space.
- **A structure block:** sneak and use a Template Link on it. It has to be in save mode and can't have a rotation or mirror. If the resources already have that template, make sure the structure block has the current version loaded.

The beam shows the status, and the link's screen has the actions for it:

| Beam | Status | Actions |
| --- | --- | --- |
| none | up to date | |
| blue | your build changed, or the template is new | push, or revert your changes |
| yellow | the resources changed | pull |
| red | both changed | keep your build or take theirs |
| red | the template was removed from the resources | add it again |

- Pushing needs a development environment and a `data/<namespace>` folder in your resources. By default the resources are `src/main/resources` next to the `run` folder. For a different layout, list the folders in the `ametrin_structures.template_sources` system property, separated like a classpath:

  ```groovy
  configureEach {
      systemProperty 'ametrin_structures.template_sources', file('src/main/resources').absolutePath
  }
  ```

- If a structure block saved the template in this world before, the game loads that copy instead of the resources. "Move saved copy" on the link's screen moves it to the backups.
- The beam updates when the link's chunk loads, up to about 10 seconds after blocks in the build change, after `/reload` and when you open the link. Changed entities don't update it by themselves.
- To also update it when the templates in the resources change, like after a git pull, turn on `watch_templates` in `config/ametrin_structures-local.toml` and reopen the world.
- If checking big builds causes lag while you edit them, turn off `check_links_on_chunk_save` in the same file. Block changes then only show at the other times above.
- While you look at the link or hold one, the blocks that differ from the resources are outlined.
- When a pull replaces your build, or a push replaces a version you didn't have, the replaced version is saved in the world. A structure block can load it by the name shown in chat. Only the last two are kept per template, which you can change with `template_backups` in the same config file. 0 turns backups off. To keep one for longer, rename its file in `<world>/generated/ametrin_structures_backup/`.
- Pushes and pulls apply to the running game until the next `/reload`. After that it uses the built resources again, so rebuild them first.
- Without a development environment, or for a namespace your resources have no `data` folder for, links compare with the installed mods and datapacks. Everything except pushing works. "Save to world" writes the build to `<world>/generated/` instead, so a builder can send the file to someone who has the project.
- Turn off "Linked" for builds that should stay private, like older versions and experiments.
- Mobs that move count as changes. Give them `NoAI`, use a [fixture](fixtures.md) or turn off "Entities".
- Leashes keep the position of the original fence. A mob pulled more than 12 blocks away from it breaks loose and drops the lead, which counts as a change.
- Structure void is put back when pulling. Templates with several palettes aren't supported.

### Using structure blocks

You can also save templates with structure blocks and copy them into the project with commands. This doesn't check for changes in the resources, so `export_templates` can overwrite newer versions.

- `/ametrin structures save [radius]` saves every structure block in save mode within `radius` blocks (64 by default), as if you pressed each one's save button.
- `/ametrin structures export_templates [namespace]` copies the templates your structure blocks saved in this world (in `<world>/generated/`) into the project's resources at `data/<namespace>/structure/`. It needs the same setup as pushing. Namespaces without a `data/<namespace>` folder are skipped, so edited vanilla templates or other mods' templates stay out.

The world keeps its saved copies, and the game loads those before the mod's own. Delete them from `generated/` once you're done, otherwise they hide later changes to your resources.

### Templates from older versions

Templates saved in an older Minecraft version still load, but the game upgrades them every time it loads them. `StructureTemplateUpdater` upgrades them in place during datagen. Pass your resources to the data run as an input:

```gradle
programArguments.addAll '--input', file('src/main/resources/').getAbsolutePath()
```

```java
// Datagen
event.addProvider(new StructureTemplateUpdater(event.getInputs()));
```

Then commit the updated files. Running it once after each Minecraft update is enough.

## 3. Declare the structure

```java
public final class ExampleStructures {
    public static final StructureBootstrap STRUCTURES = new StructureBootstrap("examplemod");

    public static final StructureSetKeys RUINED_TOWER = STRUCTURES.registerSet("ruined_tower", set -> set
            .evenSpreadPlacement(18, 0.6F)
            .modular(tower -> tower
                    .surface()
                    .single("ruined_tower")
                    .filterHeightRange(63, 120)
                    .biomes(BiomeTags.IS_FOREST)));
}
```

- `registerSet(...)`: declares a structure set and returns the keys of the set and its structures.
- `evenSpreadPlacement(18, 0.6F)`: attempts are at least 18 chunks apart, about 24 on average, and 60% of them generate.
- `modular(...)`: adds a modular structure to the set.
- `surface()`: puts the structure's origin on the surface.
- `single("ruined_tower")`: places the template `examplemod:ruined_tower`.
- `filterHeightRange(63, 120)`: only generates where the start height is between Y 63 and 120, so the tower stays off high mountains.
- `biomes(...)`: where it can generate. Defaults to all overworld biomes.

## 4. Add it to datagen

Structures are fully data-driven, so they only need to be added in datagen:

```java
modBus.addListener(GatherDataRegistryEntriesEvent.class, ExampleStructures.STRUCTURES::addTo);
```

Run datagen and start the game. `/locate structure examplemod:ruined_tower` should find it. If it doesn't generate where you expect, the [spread report](debugging.md#spread-report) helps you figure out why.

## Next steps

- [Structures](structures.md) covers the rest of the builder: several templates, heights, foundations, terrain adaptation, filters, processors and sets with several structures.
- [Jigsaw layouts](jigsaw.md) covers structures grown from template pools.
- [Fixtures](fixtures.md) covers loot, mobs and spawners.
- [Debugging](debugging.md) covers the commands for tuning structures.
