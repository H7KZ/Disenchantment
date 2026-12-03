# CLAUDE.md

@../AGENTS.md

## Claude Code

- Subagents in `.claude/agents/`: `code-reviewer` (review a diff against the invariants) and `nms-implementer` (add a
  Minecraft version). Skills in `.claude/skills/`: `/build` (full verify) and `/new-version <version>`.
- Shared rules belong in `AGENTS.md`; keep this file to Claude-only additions.
