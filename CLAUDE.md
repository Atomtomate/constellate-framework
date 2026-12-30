# Constellate framework

The app framework and shared library of
[Constellate](https://github.com/Atomtomate/constellate), its owner's collection of separate apps,
and the design of the broker they talk over. What belongs here and what does not is in
[`ROLE.md`](ROLE.md), which every session reads.

## Nothing private in here

This repository is public. No real data, name, place or server address of the owner's goes into a
file, a commit, a pull request or a test: examples are invented. No session ids or links to sessions
either, the line a tool adds under a commit or a pull request aside. A decision of the owner's is
written as the decision and its date, never in their own sentences.

## Working agreement

- **Ask before a major decision**: one that is expensive to reverse, changes a rule here, or
  contradicts Constellate's decisions. Every question comes with options and a recommendation.
- **Work starts from what the owner approved**, and what may be merged without asking them is
  small: [`coordinator.md`](.claude/agents/coordinator/coordinator.md), "The plan" and "Merging".
- **One short plan per piece, and no other plan documents.** It names the piece's size in lines and
  its test time, and is part of the pull request's text.
- **A branch per task, a pull request at its end, never a commit to `main`.** It opens as a draft.
  Its text is the only text of the change and becomes the message of the squash commit, the one way
  a pull request is merged: what was done and why, how it was checked, **Review**, **Measured**
  (lines added and test time, beside the plan's), what fought back, and what is left open.
- **Every pull request gets its `pr-review` pass**, by the manual's
  [rules](.claude/agents/CLAUDE.md#the-two-families). Its brief is the output of
  `python scripts/review_briefs.py` and nothing else. Say what was dismissed and why.
- **Ready means** green, going into `main`, waiting on nothing ("merge after #N"), and reviewed, as
  `scripts/check_pr.py` reads it from the text. That check lets a draft pass, so merge only once the
  run that the ready mark starts is green and its last line says "ready". Its "Not run" opening is
  not used here: the owner has exempted nothing.

Implementation goes through the shared agents, by their manual,
[`.claude/agents/CLAUDE.md`](.claude/agents/CLAUDE.md). What that manual leaves to a project, and
which of its steps have no counterpart here, is in
[`.claude/agents.local.md`](.claude/agents.local.md).

## Decisions

One line each, dated. The owner's decisions about the framework and the exchange are in Constellate's
[general design](https://github.com/Atomtomate/constellate/blob/main/docs/design/general.md) and are
not repeated here.

- What binds every project of Constellate binds this one: the
  [shared design](https://github.com/Atomtomate/constellate/blob/main/docs/design/README.md)
  (2026-12-27). `ROLE.md` says which of its pages to read, and up to which change it is followed.
- What the shared design leaves open is not settled here. A trial gives evidence, the proposal goes
  through
  [`changes.md`](https://github.com/Atomtomate/constellate/blob/main/docs/design/changes.md), and the
  owner decides (2026-12-27).
- This repository holds code, and few documents (the owner, 2026-12-27).
- The first piece is two small apps that talk over a real broker, one of which misses changes and
  catches up. They stay under `examples/`, with short documentation that a later session can learn
  from (the owner, 2026-12-27).
- In them, the app that announces changes keeps its own numbered list of them, so that a crash before
  the announcement loses nothing (the owner, 2026-12-27).
- A second pair tries the other way: an app that keeps only the newest state of each thing. It
  compares with the broker at each connection and sends what differs, deletions included. After a
  restored backup of the app, its older data wins at once (the owner, 2026-12-28).
- The importer interface comes before those two apps, since Music builds its artist, album and song
  importers on it. The owner reviews each before the next, and how the data is stored is designed
  after them (the owner, 2026-12-27).
- The importer interface is a design in work: the first real importers will change it, and each
  change goes to the owner (the owner, 2026-12-27).
- Fetching only what is new since the last import is not part of the interface. One app needs it and
  keeps it, since it works through addresses that `import` accepts. A second app that needs it is the
  reason to look again (the owner, 2026-12-30).
- Sessions here start on the model that `.claude/settings.json` names. The session that has a small
  piece builds it itself, the coordinator included; specialists build the large ones (the owner,
  2026-12-30).
- Every session here has the shared agents attached, without asking again (the owner, 2026-12-27).

## Where things are

| Path | What |
|---|---|
| `ROLE.md` | What this project holds, and what it leaves to the others. |
| `importer/` | `Importer`, the contract between whatever brings things in from a source and the app that uses it. |
| `examples/` | Two pairs of small apps over a real broker, one for each way to announce changes: [`examples/README.md`](examples/README.md). |
| `scripts/` | The checks, and what makes a checkout ready: [`scripts/README.md`](scripts/README.md). |
| `docs/friction/` | One note per time the way of working failed an agent. |
| `.claude/agents/` | The shared agents, a submodule. Changed in `Atomtomate/agents`, never here. |
| `.claude/agents.local.md` | This project's answers to them. |
| `.githooks/` | `post-checkout` fills the submodule; `pre-commit` runs the build's checks. |

## Style

How code is written is the agents' [`coding.md`](.claude/agents/coding/coding.md), and
[`kotlin.md`](.claude/agents/coding/kotlin.md) for Kotlin. Lines wrap at 100
columns.
