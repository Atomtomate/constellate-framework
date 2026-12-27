# constellate-framework

The app framework of [Constellate](https://github.com/Atomtomate/constellate), a collection of apps
that each run alone and cooperate over a message broker when they opt in. It is to give an app
a ready structure and the code every app would otherwise write again. So far it holds the base class
for importers, in [`importer/`](importer/src/main/kotlin/constellate/framework/Importer.kt).

Working here: `python scripts/ready.py` in a new clone, then [`CLAUDE.md`](CLAUDE.md). The agents
under `.claude/agents` are a private submodule; everything else works without them.
