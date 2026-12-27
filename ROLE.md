# The role of the framework

The app framework and shared library of
[Constellate](https://github.com/Atomtomate/constellate), and the design of the exchange, the
message broker its apps talk over. The sections are the
[shared design](https://github.com/Atomtomate/constellate/blob/main/docs/design/README.md)'s.

## Holds

- The common app structure: four places (message, database, core logic, UI) under three levels of
  separation (modules, coroutines, threads).
- The code every app would otherwise write again: the importers' contract first, then the broker
  code.
- The working out of the exchange, by trials whose results are proposed to the shared design.

## Leaves to others

- What binds every project, and the message specs once there are any: Constellate's shared design.
- An app's rules and data, and whether it uses the framework at all: the app.
- Running the broker: the session for the owner's server and PC. This project says what is needed.
- The one health answer and the application that shows it: open in the shared design.

## Offers

- [`Importer`](importer/src/main/kotlin/constellate/framework/Importer.kt), for an app that brings
  things in from a source. Its design is still in work.

An app takes the framework in as a submodule `framework`, pinned to a commit, and fetches it without
`--recursive`, since the agents inside are private. Its `settings.gradle.kts` says
`includeBuild("framework")`, and a module is a dependency such as `constellate.framework:importer`.

## Uses

Nothing of another project.

## Must read

- [`general.md`](https://github.com/Atomtomate/constellate/blob/main/docs/design/general.md),
  [`changes.md`](https://github.com/Atomtomate/constellate/blob/main/docs/design/changes.md),
  [`app-framework.md`](https://github.com/Atomtomate/constellate/blob/main/docs/design/app-framework.md)
  and [`exchange.md`](https://github.com/Atomtomate/constellate/blob/main/docs/design/exchange.md):
  always.
- [`observability.md`](https://github.com/Atomtomate/constellate/blob/main/docs/design/observability.md):
  before anything reports how an app is.
- [`hub.md`](https://github.com/Atomtomate/constellate/blob/main/docs/design/hub.md): before any
  interface code.

## Follows

Follows the shared design up to change 4.

## Open

- How the hub gets one version of what its apps share, when each app pins its own.
- Whether the list of things without a permanent id, and the sync that fills it in (change 3), become
  shared code here. That waits for the knowledge base.
- Whether an app on another Kotlin version than the framework's can take it in.
- What the framework guarantees at each level of separation.
- How closely it describes storage.
- The exchange's open questions, which its page lists.
