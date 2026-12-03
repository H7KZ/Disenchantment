# Engineering Documentation

Technical documentation for contributors working on the Disenchantment codebase. Server admins: see
[../user/](../user/README.md).

## Contents

| File                                           | Description                                                                                       |
|------------------------------------------------|---------------------------------------------------------------------------------------------------|
| [ARCHITECTURE.md](ARCHITECTURE.md)             | System design, module dependency diagram, NMS abstraction layer, event flow, and key patterns     |
| [SETUP.md](SETUP.md)                           | Developer environment setup - JDK, Maven, Spigot BuildTools, IDE configuration                    |
| [CONTRIBUTING.md](CONTRIBUTING.md)             | Contribution guide - reporting issues, code style, PR process, releasing                          |
| [CONVENTIONS.md](CONVENTIONS.md)               | Comment, Javadoc, typography, naming and documentation rules, and how they are checked            |
| [TESTING.md](TESTING.md)                       | Test structure, how to run tests, what is tested, and how to write new tests                      |
| [E2E.md](E2E.md)                               | Real-server e2e suite on Proofstone (`e2e/`): scenarios, cells, how to run it                     |
| [ADDING_NEW_VERSION.md](ADDING_NEW_VERSION.md) | Step-by-step guide for adding support for a new Minecraft version                                 |
| [RECIPES.md](RECIPES.md)                       | Checklists for common changes: subcommand, config option, locale message, API event, listener     |
| [GLOSSARY.md](GLOSSARY.md)                     | Domain terms used in code, config and docs                                                        |

## Quick orientation

Disenchantment is a multi-module Maven project. The `core/` module contains all shared logic; five `v*` modules provide
version-specific NMS implementations; `dist/` shades everything into the final JAR.

- **Environment setup:** [SETUP.md](SETUP.md)
- **Understand the codebase:** [ARCHITECTURE.md](ARCHITECTURE.md)
- **Submit a PR:** [CONTRIBUTING.md](CONTRIBUTING.md) and [CONVENTIONS.md](CONVENTIONS.md)
- **Add a new MC version:** [ADDING_NEW_VERSION.md](ADDING_NEW_VERSION.md)
- **Add a command, config option, event ...:** [RECIPES.md](RECIPES.md)

## Repository layout

```
Disenchantment/
  core/           Shared logic (main class, config, events, listeners, GUIs, NMS interface)
  v1_18_R1/       NMS for MC 1.18 - 1.20.4
  v1_20_R4/       NMS for MC 1.20.5 - 1.20.6
  v1_21_R1/       NMS for MC 1.21 - 1.21.4
  v1_21_R4/       NMS for MC 1.21.5 - 1.21.7
  v1_21_R5/       NMS for MC 1.21.8 - 1.21.11+ and 26.x.x (LATEST fallback)
  dist/           Shading module: assembles the final plugin JAR
  e2e/            Real-server e2e suite (separate Maven project, not in the root reactor)
  docs/           Documentation (index: docs/README.md)
  store/          Marketplace page copy
  assets/         Banner, GIFs and screenshots
  .github/        CI workflows and scripts
  target/         Build output (Disenchantment-<version>.jar)
```
