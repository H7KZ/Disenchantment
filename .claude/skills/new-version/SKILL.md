---
name: new-version
description: Step-by-step checklist for adding support for a new Minecraft version to Disenchantment.
disable-model-invocation: true
argument-hint: [minecraft-version e.g. 1.21.12]
---

Add Minecraft version $ARGUMENTS support to the Disenchantment plugin.

1. Read `docs/engineering/ADDING_NEW_VERSION.md` and `docs/internals/NMS.md` ("Version Detection").
2. Decide: does $ARGUMENTS already resolve to the right module (patch of a known line, or newer than the table ->
   `LATEST`)? Then only an enum entry is needed, and only if code must compare against it (Case A). If Spigot internals
   used by the closest module changed, it is Case B (new module).
3. Follow the matching case in `ADDING_NEW_VERSION.md` step by step, confirming each step.
4. Verify with `mvn clean verify -B --offline`. A new Spigot version needs BuildTools, which the user runs:
   `java -jar BuildTools.jar --rev $ARGUMENTS --remapped`.
5. Walk the summary checklist at the end of `ADDING_NEW_VERSION.md` and report each item as done or not done.
