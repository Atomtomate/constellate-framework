# A rule audit asks for what the review's report shape forbids

**Agent:** `pr-review`
**Summary:** The owner asked for a pass that also names, rule by rule, which rules were kept. The
definition's report allows "no list of what was checked and found sound" and "this shape and no
other", so the run had to break one of the two. It added one `**Kept:**` line.
**Retro:** Unprocessed

The brief for pull request #5 said: "check, rule by rule, and name the file and line of each rule
that is broken ... Say too which you checked and found kept." `pr-review.md`'s `## Report` gives a
fixed shape with no place for that, and its weight on brevity is deliberate. An owner who wants to
know that the agents' rules hold will ask again, and each run will settle the conflict its own way.

What would remove it: a sentence in `pr-review.md`'s `## Report` that a brief asking for a rule
audit gets one `**Kept:**` line of rule names after **Measured**, or that it never does and the
return says so.
