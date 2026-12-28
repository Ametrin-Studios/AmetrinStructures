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

Use [template links](templates.md#template-links) to get templates into your project and to edit them later. They show when your build and the template in the resources differ, so you don't overwrite newer changes. [Templates](templates.md) also covers saving with structure blocks and upgrading templates from older Minecraft versions.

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

Run datagen and start the game. `/locate structure examplemod:ruined_tower` to find you structure. If it doesn't generate where you expect, the [spread report](debugging.md#spread-report) helps you figure out why.

## Next steps

- [Structures](structures.md) covers the rest of the builder: several templates, heights, foundations, terrain adaptation, filters, processors and sets with several structures.
- [Jigsaw layouts](jigsaw.md) covers structures grown from template pools.
- [Templates](templates.md) covers template links, structure blocks and upgrading templates from older versions.
- [Fixtures](fixtures.md) covers loot, mobs and spawners.
- [Debugging](debugging.md) covers the commands for tuning structures.
