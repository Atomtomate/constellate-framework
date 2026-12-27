# constellate-framework

The app framework of [Constellate](https://github.com/Atomtomate/constellate), a collection of apps
that each run alone and cooperate over a message broker when they opt in. It will give an app a
ready structure and the code every app would otherwise write again, the broker code first. The
repository is set up to be worked in; nothing is built yet.

Working here: `python scripts/ready.py` in a new clone, then [`CLAUDE.md`](CLAUDE.md). The agents
under `.claude/agents` are a private submodule; everything else works without them.
