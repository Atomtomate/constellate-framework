# The shared design cannot be read from a review session

**Agent:** `pr-review`
**Summary:** The direction angle could not check the change against the pages `ROLE.md` says to read
always; one finding rests on `ROLE.md`'s summary of them instead of the pages.
**Retro:** Unprocessed

Reviewing pull request #2, the direction angle needed `general.md` and `app-framework.md` of
`Atomtomate/constellate`, which `ROLE.md`'s "Must read" names as "always". The session has only
this repository attached:

> gh: GitHub access to this repository is not enabled for this session. (HTTP 403)

Every review here meets this, since every change is judged against that design. What would remove
it: the brief, or the session that starts `pr-review`, attaches `Atomtomate/constellate` read-only,
or `review_briefs.py` says in the brief that it is not attached, so the reviewer knows before it
tries.
