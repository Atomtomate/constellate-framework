# detekt's depth check does not see inside `withContext`

**Agent:** `pr-review`
**Summary:** `kotlin.md` names detekt's `NestedBlockDepth` as the check for its two-level rule, but
the check counts nothing inside the lambda of a call it does not know, so every function written
`= withContext(Dispatchers.IO) { ... }`, the shape the same page asks for around blocking calls, is
unchecked. A build that passes says nothing about depth there.
**Retro:** Unprocessed

Reviewing a branch that turned on `allowedDepth: 2` and said "a third level fails", I probed
detekt `2.0.0-alpha.8` in a scratch copy. A block-body function with `while`, `try` and `use`
nested failed, as the branch said. The same three levels inside `withContext(Dispatchers.IO) { }`,
as an expression body or as a statement, passed. The rule's visitor counts `if`, loops, `when`,
`try`, and the lambdas of `run`, `let`, `apply`, `with`, `use` and `forEach`, a list fixed in its
code, and does not descend into other lambdas. `supervisorScope`, `coroutineScope` and
`runBlocking` bodies escape it the same way.

What would remove it: `kotlin.md`'s "Checks" saying that detekt carries the depth rule only outside
coroutine builders, so a review counts those by hand, or a check of the fleet's that counts them.
