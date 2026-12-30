# `agents.local.md`: this repository's answers to the shared agents

The agents in `.claude/agents/` know nothing about this repository. A definition that says "read
`../agents.local.md`" means this file. A section that says *not yet* stays so until the first piece's
plan fills it; an agent that needs it reports that instead of inventing an answer.

## File ownership

Not yet: which specialist owns which files is settled in the plan of the first large piece. `scripts/`, `.githooks/`,
`.github/`, the documents and this file belong to the session, never to a specialist.

## The contract, and the order

Not yet. The format of a message spec is open in the shared design, and the specs will live there.

## The architecture standard

Not yet. Until the owner has settled one, read the imports.

## Where direction and the record live

- Direction: [`ROLE.md`](../ROLE.md), the root [`CLAUDE.md`](../CLAUDE.md#decisions)'s decisions,
  and Constellate's documents where they link them.
- The plan of a piece, and what is in flight: the open pull requests' texts.
- Friction notes: [`docs/friction/`](../docs/friction/README.md).

Where the manual names a file or script that is not here:

| The manual says | Here |
|---|---|
| a handoff, its "What remains open" | sections of the pull request's text; what outlives it becomes an issue |
| a review report in `docs/reviews/` | `.work/review.md`, which git ignores |
| `open_work.py` | `git log origin/main`, and `gh api` for the open pull requests |
| `worktree_status.py`, `close_report.py`, `check_board.py` | nothing; `git status` before the turn ends |
| open questions | "Open" in [`ROLE.md`](../ROLE.md#open) |
| a roadmap, ADRs, boards | none yet |

A decision that touches the shared design goes to Constellate's coordinator, by the way the root
`CLAUDE.md` names. A change to the agents goes to the agents' coordinator.

## Sessions

Names only: ids, links and anything private stay out of this public repository.

- Coordinator: "Constellate framework: coordinator", a cloud session. The shared design's:
  "Project overview: coordinator". The server and the broker on it: "Operations: server and PC".
  The agents', for changes to the agents: "Coordinator Agents" (2026-12-27)
- Desk: none yet; the coordinator asks the owner in its own chat until they choose (2026-12-27)
- Documentation session: none (2026-12-27)
- Standing reviewer: none (2026-12-27)
- Boards: none (2026-12-27)
- Scheduled tasks: none (2026-12-27)
- Pre-approved kinds of change: none (2026-12-27)
- Exempt from `pr-review`: nothing (2026-12-27)
- Busy mode: off (2026-12-27)
- Facts and permissions the owner gave: the dated decisions in the root `CLAUDE.md` (2026-12-27)

## Review reports and modes

The plan's size and test time go into the `--known` file of `scripts/review_briefs.py`. The report
is `.work/review.md`. The caller puts the commit, the `Reviewer:` line, the verdict and each finding
with what was done about it under **Review** in the pull request's text.

| Mode | When | Plan | Who builds |
|------|------|------|-----------|
| small | the manual's **tiny** bar | a paragraph | the session that has the piece, the coordinator included |
| large | everything else | one short plan with its size and test time, which the owner says yes to and `pr-review` reads before code | the specialists |

That the session builds small pieces departs from `coordinator.md`, which gives them to an agent, and
from the manual's list, which names a specialist for ordinary building (the owner, 2026-12-30).

Session size: one session per pull request, the coordinator aside. `.claude/settings.json` sets
`autoCompactWindow`, and the model a session starts with unless another is chosen for it, which wins.

## Invariants the reviewer enforces

- Nothing private in the repository (root [`CLAUDE.md`](../CLAUDE.md#nothing-private-in-here)).
- An app runs with no broker configured, and the framework stays a default and not a condition
  (Constellate's general design, decisions 1 and 10).

## Anti-patterns of this project

None yet.

## Toolchain

`python scripts/gates.py` runs the checks of `record.yml`; the commit hook runs it too. Each script's
job is in [`scripts/README.md`](../scripts/README.md).

The code is Kotlin on a JDK 21. `./gradlew build` builds, tests and checks it (compiler warnings,
ktlint, detekt), and needs a `nats-server` ([how](../examples/README.md#run-the-first-pair)).
`./gradlew ktlintFormat` repairs the layout. The build is not in `gates.py`, so that a commit does not
wait for it; `framework.yml` runs it on GitHub.

Where this project departs from the agents' [`kotlin.md`](agents/coding/kotlin.md):

- The guide lets only a kept connection be retried without end. The examples also retry so when nobody
  made the stream yet (10059), when it was replaced (409), and when another sender was faster
  (10071). Every other failure fails at once.
- The tests start `nats-server` themselves instead of through Testcontainers, which needs Docker.

## The running stack, and walking the product

There is none. `ops` and `qa` have nothing to work on yet.
