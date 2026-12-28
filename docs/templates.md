# Templates

This page covers how to get templates into your project, keep them in sync with your world and upgrade them after a Minecraft update.

## Template links

A template link connects a build in your world with its template in the project's resources and shows when they differ. It remembers which version your build is based on, so it can tell your changes from changes to the resources.

### Linking a build

Template Links are in the operator items tab. There are three ways to start:

- **A new build:** place a link next to it, enter a template name like `examplemod:ruined_tower` and the offset and size of the build, then push.
- **A template from the resources:** place a link, enter the template name and pull it into an empty space.
- **A structure block:** sneak and use a Template Link on it. It has to be in save mode and can't have a rotation or mirror. If the resources already have that template, make sure the structure block has the current version loaded.

Turn off "Linked" for builds that should stay private, like older versions and experiments.

### Status

The beam color on the template link shows its status.

| Beam | Status | Actions |
| --- | --- | --- |
| none | up to date | |
| blue | your build changed, or the template is new | push, or revert your changes |
| yellow | the resources changed | pull |
| red | both changed | keep your build or take theirs |
| red | the template was removed from the resources | add it again |

- The beam updates when the link's chunk loads or saves, after `/reload` and when you open the link.
- To also update it when the templates in the resources change, like after a git pull, turn on `watch_templates` in `config/ametrin_structures-local.toml` and reopen the world.
- If checking big builds causes lag while you edit them, turn off `check_links_on_chunk_save` in `config/ametrin_structures-local.toml`. Block changes then only show after the other events mentioned above.
- While you look at the link or hold one, the blocks that differ from the resources are outlined.

### Setup

Pushing needs a development environment and a `data/<namespace>` folder in your resources. By default the resources are `src/main/resources` next to the `run` folder. For a different layout, list the folders in the `ametrin_structures.template_sources` system property, separated like a classpath:

```groovy
configureEach {
    systemProperty 'ametrin_structures.template_sources', file('src/main/resources').absolutePath
}
```

Without a development environment, or for a namespace your resources have no `data` folder for, links compare with the installed mods and datapacks. Everything except pushing works. "Save to world" writes the build to `<world>/generated/` instead, so a builder can send the file to someone who has the project.

Pushes and pulls apply to the running game until the next `/reload`. So restart before you test the changes in other worlds.

If a structure block saved the template in this world before, the game loads that copy instead of the resources. "Move saved copy" on the link's screen moves it to the backups.

### Backups

When a pull replaces your build, or a push replaces a version you didn't have, the replaced version is saved in the world. A structure block can load it by the name shown in chat. Only the last two are kept per template, which you can change with `template_backups` in `config/ametrin_structures-local.toml`. 0 turns backups off. To keep one for longer, rename its file in `<world>/generated/ametrin_structures_backup/`.

### Limitations

- Mobs that move count as changes. Use a [fixture](fixtures.md), give them `NoAI` or turn off saving Entities.
- Leashes keep the position of the original fence (existing vanilla bug). A mob pulled more than 12 blocks away from it breaks loose and drops the lead, which counts as a change.
- Templates with several palettes aren't supported.

## Structure blocks

You can also save templates with structure blocks and copy them into the project manually or with commands. This doesn't check for changes in the resources, so `export_templates` can overwrite newer versions.

- `/ametrin structures save [radius]` saves every structure block in save mode within `radius` blocks (64 by default).
- `/ametrin structures export_templates [namespace]` copies the templates your structure blocks saved in this world (in `<world>/generated/`) into the project's resources at `data/<namespace>/structure/`. It needs the same [setup](#setup) as pushing. Namespaces without a `data/<namespace>` folder are skipped, so edited vanilla templates or other mods' templates are ignored.

The world keeps its saved templates which the game loads before the templates built into the mod (like a datapack). So delete them from `generated/` once you're done, otherwise they hide later changes to your resources.

## Templates from older versions

Templates saved in an older Minecraft version still work, but the game upgrades them every time it loads them which hurts performance. `StructureTemplateUpdater` upgrades them in place during datagen. Pass your resources to the data run as an input:

```gradle
programArguments.addAll '--input', file('src/main/resources/').getAbsolutePath()
```

```java
// Datagen
event.addProvider(new StructureTemplateUpdater(event.getInputs()));
```

Then commit the updated files. Running it once after each Minecraft update is enough.
