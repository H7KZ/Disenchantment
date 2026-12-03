# Contributing to Disenchantment

Thank you for contributing. This document covers the developer-side details - code style, PR process, testing
expectations and releasing. For environment setup see [SETUP.md](SETUP.md). For a codebase
overview see [ARCHITECTURE.md](ARCHITECTURE.md).

## Reporting issues

Before opening a new issue, search [existing issues](https://github.com/H7KZ/Disenchantment/issues) to avoid duplicates.

- **Bug reports** - Use the [Bug Report](https://github.com/H7KZ/Disenchantment/issues/new?template=bug_report.md)
  template. Include: server software and version, Java version, Disenchantment version, full list of other installed
  plugins, and the exact steps to reproduce. Attach any relevant console output and, if applicable, enable
  `logging.level: DEBUG` in `config.yml` before reproducing to get the full operation trace.
- **Feature requests** - Use
  the [Feature Request](https://github.com/H7KZ/Disenchantment/issues/new?template=feature_request.md) template.
  Describe the use case, not just the feature.
- **New Minecraft version support** - Open an issue if you notice a new MC version has been released and Disenchantment
  does not yet support it. The process is documented in detail in [ADDING_NEW_VERSION.md](ADDING_NEW_VERSION.md).

## Development setup

See [SETUP.md](SETUP.md) for the full setup walkthrough. Summary:

1. Install JDK 21+ and Apache Maven.
2. Run Spigot BuildTools with `--remapped` for `1.18`, `1.20.6`, `1.21.1` and `1.21.8`.
3. `git clone https://github.com/H7KZ/Disenchantment.git && cd Disenchantment`
4. `mvn clean verify -B` - output is `target/Disenchantment-<version>.jar`.

## Project structure

| Module      | Artifact ID               | Purpose                                                                     |
|-------------|---------------------------|-----------------------------------------------------------------------------|
| `core/`     | `disenchantment-core`     | Main plugin class, config, commands, events, listeners, GUIs, NMS interface |
| `v1_18_R1/` | `disenchantment-v1_18_R1` | NMS for 1.18 - 1.20.4 (uses NBT package for repair cost)                    |
| `v1_20_R4/` | `disenchantment-v1_20_R4` | NMS for 1.20.5 - 1.20.6 (uses NBT package for repair cost)                  |
| `v1_21_R1/` | `disenchantment-v1_21_R1` | NMS for 1.21 - 1.21.4 (Bukkit API, no NBT)                                  |
| `v1_21_R4/` | `disenchantment-v1_21_R4` | NMS for 1.21.5 - 1.21.7                                                     |
| `v1_21_R5/` | `disenchantment-v1_21_R5` | NMS for 1.21.8 - 1.21.11+, 26.x.x (LATEST fallback)                         |
| `dist/`     | `disenchantment-dist`     | Shading module - assembles the final plugin JAR                             |

## Code style

Match the existing formatting throughout. The rules:

- **Indentation:** 4 spaces (no tabs).
- **Braces:** opening brace on the same line as the statement (`if (x) {`, not on a new line).
- **Static imports:** use static imports for the five global statics - `Disenchantment.plugin`, `Disenchantment.nms`,
  `Disenchantment.config`, `Disenchantment.localeConfig`, `Disenchantment.logger`.
- **Listener pattern:** use `EventExecutor` with configurable `EventPriority` (see the existing `DisenchantListener` as
  the template). Do not use `@EventHandler` for the anvil event listeners.
- **Third-party JARs:** place them in the relevant module's `libs/` directory and declare them as `system`-scope Maven
  dependencies in that module's `pom.xml`. Do not commit JARs that belong in a public Maven repository.
- **Error handling:** wrap event handler bodies in a `try/catch` that delegates to `DiagnosticUtils.throwReport(e)`.
  This ensures all crashes are reported with context instead of being silently swallowed.
- **Comments, Javadoc and typography:** follow [CONVENTIONS.md](CONVENTIONS.md); `python .github/scripts/check-conventions.py`
  and `python .github/scripts/check-javadoc.py --strict` check them.

## Pull request process

1. Fork the repository and create a branch from `master`. Branch names are not enforced but `feat/`, `fix/`, `nms/`,
   `docs/` prefixes help reviewers at a glance.
2. Make your changes following the code style above.
3. Add or update tests for any logic changes. See [TESTING.md](TESTING.md) for guidance.
4. Test on a real server with at least the Minecraft versions your change affects. For NMS changes, test all versions
   covered by the affected module.
5. Open a pull request against `master` with a clear description of what was changed and why. Reference any related
   issue numbers.
6. Keep PRs focused - one concern per PR is easier to review and merge.

There is no formal review SLA but smaller, well-tested PRs merge faster.

## Testing guidelines

- Unit tests live in `core/src/test/`. They use JUnit 5, MockBukkit 4.x, and Mockito.
- Extend `DisenchantmentTestBase` which sets up MockBukkit and injects `MockNMS`.
- Do not use real NMS classes in tests. Use `MockNMS` and `MockPluginAdapter`.
- The NMS layer is mocked via `Mockito.mockStatic(NMSMapper.class)` in `DisenchantmentTestBase.setUpBase()`.
- Config values can be set per-test with the `setConfig(key, value)` helper.
- Run core tests with `mvn test -pl core --offline`; the full build with `mvn clean verify -B --offline`.

See [TESTING.md](TESTING.md) for a complete guide.

## Adding a plugin adapter, command, config option or Minecraft version

- Plugin adapter: [PLUGIN_ADAPTERS.md](../internals/PLUGIN_ADAPTERS.md#how-to-implement-a-new-plugin-adapter).
- Command, config option, locale message, API event, GUI screen, listener: [RECIPES.md](RECIPES.md).
- Minecraft version: [ADDING_NEW_VERSION.md](ADDING_NEW_VERSION.md).

## Releasing

1. Open a PR to `master` that bumps the version (`revision` in `pom.xml`, `core/src/main/resources/plugin.yml`,
   `disenchantment.version` in `e2e/pom.xml`, the issue template placeholders). Merge it once CI and the e2e cells are green.
2. Tag the merge commit: `git tag -a v<version> -m "Disenchantment <version>"` and `git push origin v<version>`.
3. `.github/workflows/release.yml` builds the jar, creates the GitHub Release (generated notes, jar attached), publishes to
   Modrinth through MCReleaser and uploads to CurseForge. If the GitHub Release already exists, the run publishes nothing.

CurseForge is uploaded by a curl step, not MCReleaser. MCReleaser's CurseForge platform supports mod projects only, and this is a
Bukkit-plugin project: the step reads the game version ids from `https://dev.bukkit.org/api/game/versions` (type slug `bukkit`),
fails naming any `GAME_VERSIONS` entry it cannot resolve, and fails the job when the upload is refused. Files appear on the
CurseForge page after CurseForge's moderation.

Manual runs (Actions -> Release -> Run workflow, from `master`; `tag` with its leading `v`):
- `curseforge-dry-run`: resolve and print the CurseForge ids and the upload metadata, upload nothing. Use it after changing
  `GAME_VERSIONS`.
- `curseforge-only`: upload an already released tag to CurseForge only (the GitHub Release and Modrinth are left alone), e.g.
  after CurseForge refused an upload.
