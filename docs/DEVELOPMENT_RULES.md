# Development Rules

This document defines the default development and testing workflow for the Minecraft RPG mod (`rpgmod`).
It was carried over from MoreMinecrafts' `MOD_DEVELOPMENT_RULES.md` (decision 0008) and adapted to this repository.

## 1. Product shape: One Mod, Feature Packages

The mod ships as one Fabric mod JAR. Logical domains stay separated in code as feature packages that meet only through `core` (decision 0003):

- core
- zone
- level
- waypoint
- npc
- quest
- combat
- gear

Do not split these into separate Gradle modules or mods unless there is a concrete reason later.

## 2. Build strategy

### Foundation is built horizontally

Shared infrastructure comes first:

- registry and IDs
- data components
- networking
- keybind/input routing
- cooldown/state handling
- combat hooks
- save/sync
- common VFX hooks
- world hooks
- reusable content runtime

The goal is a stable engine before content is added in volume.

### Content is built vertically

After the shared foundation is stable, complete one content branch from start to finish before spreading work across many half-finished systems.

Preferred pattern:

1. register content
2. implement runtime logic
3. persistence/sync
4. interaction/input
5. automated tests
6. in-game validation
7. polish

Avoid keeping many content families at 10-20% completion for long periods.

## 3. Placeholder asset rule

Gameplay implementation comes before final art.

During early implementation, it is acceptable and preferred to use:

- vanilla item models
- vanilla entity models
- placeholder textures/icons
- temporary names or simple presentation

Do not block gameplay implementation on finished 3D models, animation, VFX, sound, or UI polish.

Preferred order:

behavior -> validation -> custom model/animation/VFX/sound/UI polish

## 4. Development harness is a first-class module

Maintain a dedicated dev/test surface instead of relying only on normal progression.

GameTests live in `src/gametest` (a separate source set that is never in the release JAR). Test commands and debug helpers that must run in a normal game go in a clearly named `dev` area and must be disabled outside development.

The dev layer may provide:

- test commands
- direct item/equipment grants
- mob spawning
- skill/effect triggering
- debug state inspection
- deterministic GameTests
- test-world helpers

Development utilities must be isolated so they can be disabled or excluded from production behavior if needed.

## 5. Testing hierarchy

Use the cheapest suitable test layer first.

### A. JUnit for pure logic

Use ordinary unit tests for logic that does not require a running Minecraft instance.

Examples:

- damage and level-scaling formulas
- cooldown math
- quest state machines
- target selection
- deterministic progression rules

### B. GameTest for Minecraft behavior

Use Minecraft/Fabric GameTest when behavior depends on an actual game environment.

Examples:

- entity spawning
- block interaction
- item use
- combat effects
- status application
- inventory behavior
- world interaction
- tick-dependent gameplay

Prefer deterministic automated tests over repeated manual reproduction.

### C. runClient/runServer for visual and integration validation

Use Loom development runs for:

- UI
- rendering
- particles/VFX
- animation
- sound
- input feel
- full integration
- manual gameplay validation

The development instance is the normal place for interactive testing. Do not copy built JARs into a normal launcher instance for every iteration.

## 6. HotSwap rule

When the development client/server is already running, use JVM/IDE HotSwap where practical for method-body changes.

Good candidates:

- constants
- formulas
- conditions
- particle counts
- AI calculations
- internal method logic

Do not assume HotSwap is valid for structural changes.

Restart the development process when changing things such as:

- registry entries
- new or removed fields/methods
- method signatures
- inheritance
- mixins
- initialization/bootstrap structure
- networking packet schemas
- other class-structure changes

## 7. Restart policy

Minecraft restarts are not the default test loop.

Preferred loop:

```
code change
  -> JUnit when possible
  -> GameTest when Minecraft behavior is required
  -> HotSwap into an existing dev run when safe
  -> restart runClient/runServer only for structural/bootstrap changes
```

The goal is to minimize full restarts while keeping validation reliable.

## 8. Initial vertical slice

Phase 1 (decision 0006) is this slice: one region built end to end before any second region.

That slice should prove:

- registration
- runtime logic
- data/state
- persistence/sync where relevant
- input/interaction
- testing
- in-game validation

Only after this path is proven, and the owner has played it and judged it fun, should content scale outward.

## 9. Default priority

When there is tension between speed and presentation, prioritize in this order:

1. architecture correctness
2. gameplay behavior
3. automated validation
4. integration usability
5. art and polish

This document is the default rule set unless a later numbered decision record supersedes it.
