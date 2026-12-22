# Authority index

This file tells you which document is the current authority for a design question. It replaces MoreMinecrafts' `CONTENT_AUTHORITY_INDEX.md`, kept deliberately small (decision 0005).

## Current authority

| Question | Authority |
|---|---|
| What the mod is and how it is built (world structure, systems, data, phases) | [`design/DESIGN.md`](design/DESIGN.md) |
| Why a choice was made, and whether it is settled | [`decisions/`](decisions/) (numbered records) |
| How agents work in this repository | [`../AGENTS.md`](../AGENTS.md) (body on hold until the game concept is settled; follow `decisions/` meanwhile) |
| Development and testing workflow | [`DEVELOPMENT_RULES.md`](DEVELOPMENT_RULES.md) |

## Rules

- `DESIGN.md` is the single current design. When a decision changes the design, update `DESIGN.md` in the same PR and add the next numbered decision record.
- A decision record marked `확정` (settled) is authority until a later record supersedes it by number. A later record says which earlier record it replaces; the earlier record gets a one-line `Superseded by NNNN` note and is otherwise left as history.
- If `DESIGN.md` and a settled decision record disagree, that is a conflict: stop and ask the owner. Do not pick the newer file by date.
- "아직 정하지 않은 것" in `DESIGN.md` lists open questions. Nothing on that list may be decided by an agent.
- Conversation, PR descriptions, issue comments and code are not design authority until the owner's decision is written into `DESIGN.md` or a decision record.

## Settled decisions

| No. | Decision |
|---|---|
| 0001 | New repository; only build, CI and GameTest setup carried over from MoreMinecrafts |
| 0002 | Same Minecraft / Fabric versions as MoreMinecrafts 0.1.0-alpha |
| 0003 | One Gradle module, feature packages that meet only through `core` |
| 0004 | Content is datapack JSON; code is the engine |
| 0005 | One design document plus numbered decision records |
| 0006 | Phases and the fun gate |
| 0007 | Claude Code session rules |
| 0008 | MIT license and repository governance carried over from MoreMinecrafts |
| 0009 | Game systems tried first as small gray-box experiments (E1–E5); play loop capture on demand |
| 0010 | Structure tools (mcbuild, blueprints) carried over; AGENTS.md body on hold |
