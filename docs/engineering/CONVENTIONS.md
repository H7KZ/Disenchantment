# Code and documentation conventions

Status: current. Enforced by `.github/scripts/check-conventions.py` (CI workflow `conventions.yml`).

These rules apply to source, tests, build files, CI config, scripts and developer docs, so that the code reads the same
for a person and for an agent. They never justify a behaviour change.

## 1. Comments

- A comment says **why**, or states a constraint the code cannot express. It does not restate the code, narrate history
  ("was X before", "moved from Y") or address a reviewer.
- Prefer a precise name, a small method or a named constant over a comment.
- One or two lines is the norm. A longer comment needs a reason: a non-obvious invariant, a vendor quirk, a threading rule.
- No decorative separators (`// -----`). A plain one-line section label is allowed in long classes.
- No commented-out code.
- No `TODO` / `FIXME` without a GitHub issue URL on the same line.
- No ticket, plan, decision-record, issue, PR or commit references in code, tests, build files or workflows
  (`issue #73`, `PR #88`, `ADR-0004`, `commit 4352679`). State the rule or the reason in words. A URL to an external
  specification or vendor documentation is fine. Docs may reference issues and commits.

## 2. Javadoc

- Required on public and protected types and members of `core/src/main`, including the public API in `events/api/`.
  Optional on package-private code and in tests.
- Not needed on `@Override` methods: Javadoc inherits the interface's comment.
- Format: [How to Write Doc Comments for the Javadoc Tool](https://www.oracle.com/technical-resources/articles/java/javadoc-tool.html).
  The first sentence says what the element is or does, in the third person ("Returns ...").
- `@param`, `@return`, `@throws` only where the signature does not already say it; when a method documents some
  parameters, it documents all of them. Side effects and the thread a method must run on are always worth a sentence.

## 3. Typography

- ASCII punctuation in comments, build files, CI config, scripts, commit messages and developer docs: `...` for an
  ellipsis, `-`, `:`, `;` or parentheses instead of em or en dashes, straight quotes, `->` for an arrow, `x` for the
  multiplication sign, plain spaces only.
- Exempt:
  - Java string literals: log lines, chat messages and `§` colour codes are runtime output, and some are asserted.
  - Shipped resources and user copy: `core/src/main/resources/**` (including `config.yml` comments and locales),
    `docs/user/**`, `README.md`, `store/**`, `.github/ISSUE_TEMPLATE/**`.
  - Vendored code: `v1_*/src/main/java/nbt/NBTEditor_*.java`, `utils/BStatsMetrics.java`, `org/geysermc/**`.
  - Fenced code blocks and inline code in Markdown (they may quote real output).

## 4. Naming and structure

| Topic             | Rule                                                                                              |
|-------------------|---------------------------------------------------------------------------------------------------|
| Indentation       | 4 spaces (all Java files)                                                                         |
| Packages          | `com.jankominek.disenchantment.<area>`. Exception: `plugins` and `nbt` in the `v1_*` modules      |
| Interfaces        | No `I` prefix for new interfaces. Existing `I*` names are public API and stay                     |
| Version classes   | `<Name>_v1_21_R5` suffix per NMS module                                                           |
| Tests             | `core/src/test`, `<Class>Test`, extend `DisenchantmentTestBase`                                   |
| Test method names | `given<State>_when<Action>_then<Result>` for new tests                                            |
| Real-server tests | `e2e/`, `<Scenario>E2E`, separate Maven project                                                   |
| Commits           | [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/)                            |
| Generated files   | Never tracked (`target/`, `__pycache__/`)                                                         |

Error handling, logging and configuration access follow the patterns in [internals/CORE.md](../internals/CORE.md),
[internals/UTILS.md](../internals/UTILS.md) and [internals/CONFIG_SYSTEM.md](../internals/CONFIG_SYSTEM.md).

## 5. Documentation

- [docs/README.md](../README.md) is the single index; it lists every current doc with its
  [Diataxis](https://diataxis.fr/) type. Archived docs are not listed.
- One topic, one owner doc. Other docs link to the owner instead of repeating it.
- Developer docs follow section 3. Short sentences, active voice, no marketing tone.
- Agent instruction files (`.claude/CLAUDE.md`, `AGENTS.md`) hold only what an agent cannot derive from the code:
  commands, invariants, traps. One line per rule; details live here and in the docs.

## 6. Enforcement

`python .github/scripts/check-conventions.py` scans tracked files minus the exemptions above. In Java it checks
comments only, never string literals. It flags non-ASCII punctuation, references, `TODO`/`FIXME` without a URL and
separator comments, and exits 1 on any finding (`--warn` reports without failing). The `conventions.yml` workflow runs
it on every push and pull request, including Markdown-only changes that CI skips.

`python .github/scripts/check-javadoc.py` checks section 2: it lists public and protected types and members of
`core/src/main` without Javadoc, skipping `@Override` methods, members of non-exposed types, enum constants and vendored
code. It prints counts per package (`--list` for `path:line kind name`, paths to narrow the scan) and exits 1 with
`--strict`, which the same workflow uses. A declaration that genuinely cannot carry Javadoc takes a
`// conventions: allow` comment on its first line or the line above.

Scripts rather than Checkstyle: it also covers Markdown, YAML and POM files and needs no extra Maven plugin for the
offline build.

## 7. Measurements

Before: `master` at f48c63e. After: this pass. Code line counts are unchanged (`core/main` 16622, `core/test` 11292).

| Measure                                                     | Before | After |
|-------------------------------------------------------------|--------|-------|
| Non-ASCII punctuation in Java comments (core, tests, NMS)   | 143    | 0     |
| Non-ASCII punctuation in developer docs, `.claude/`, CI     | 296    | 0     |
| Ticket, issue, PR, ADR, commit refs in code, POMs, workflows| 49     | 0     |
| Decorative separator comments                               | 100    | 0     |
| `// -> ` prefixed comments                                  | 228    | 0     |
| `TODO` / `FIXME`                                            | 0      | 0     |
| Commented-out code (outside vendored code)                  | 0      | 0     |
| `.claude/CLAUDE.md` lines / approx. tokens                  | 182 / 2530 | 42 / 650 |
| Tracked generic agent guide (`.claude/BEST_PRACTICES.md`)   | 444 lines | removed |
| Docs with a generator marker                                | 27     | 0     |
| Undocumented public/protected declarations in `core/main`   | 30     | 0     |

Left as is: 140 arrows and dashes in `core` log strings and 3 in test assertion messages (runtime output); vendored code;
user copy. The NMS modules are not checked for Javadoc; their public methods are `@Override` implementations.

## 8. Sources

- Oracle, How to Write Doc Comments for the Javadoc Tool:
  https://www.oracle.com/technical-resources/articles/java/javadoc-tool.html
- JDK documentation comment specification: https://docs.oracle.com/en/java/javase/21/docs/specs/javadoc/doc-comment-spec.html
- Google Java Style Guide: https://google.github.io/styleguide/javaguide.html
- Checkstyle checks: https://checkstyle.org/checks.html
- Diataxis: https://diataxis.fr/
- Claude Code memory files: https://docs.claude.com/en/docs/claude-code/memory
- Conventional Commits 1.0.0: https://www.conventionalcommits.org/en/v1.0.0/
