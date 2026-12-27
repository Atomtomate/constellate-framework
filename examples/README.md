# Two apps over a broker

`people` keeps names and birthdays and announces each change. `calendar` shows the birthdays, and
catches up on what it missed. Each runs alone, and neither compiles against the other: they share
only the message below. It is a trial for the shared design's
[exchange](https://github.com/Atomtomate/constellate/blob/main/docs/design/exchange.md): copy from
it, but do not depend on it.

## The idea: one number

`people` saves a birthday and an entry in its numbered list of changes in one transaction. The
broker (NATS with JetStream) takes change n only as message n of the stream, so both count alike.

- `people` does not note what it has sent. It asks the broker for its last number, compares that
  message with its own change of that number, and sends what comes after. A random mark in each
  change tells apart two lists that went on from the same copy.
- `calendar` saves the last number together with the birthday, and reads on from there.

The message, on the subject `people.birthday`, is this trial's own:
`{"number": 3, "mark": "9F2C…", "name": "Ada", "birthday": "1990-05-01"}`

## Where things are

| Place in an app | `people` | `calendar` |
|---|---|---|
| Database | `PeopleStore.kt` | `CalendarStore.kt` |
| Message | `Announce.kt` | `Follow.kt` |
| Interface, and the start | `People.kt` | `Calendar.kt` |

Core logic, the fourth place, is missing: neither app has a rule of its own. The message code calls
the store, never the other way round. The tests of both apps are in `calendar`.

## Copy from it

- An app that announces: the change saved in one transaction with the data, and `announce`.
- An app that reads: the number saved in one transaction with the data, and `follow`. Another reader
  needs a store of its own and a line in `settings.gradle.kts`; `people` does not change.
- Not the message, whose format is still open, nor `System.err` as the only report of a failure.

## Run it

Install the broker with `go install github.com/nats-io/nats-server/v2@v2.15.4`, which puts it into
`$(go env GOPATH)/bin`. Then, with one terminal for each:

```
nats-server -js -sd /tmp/nats

# then type: Ada 1990-05-01
NATS_URL=nats://127.0.0.1:4222 ./gradlew -q :examples:people:run --args=/tmp/people.db

NATS_URL=nats://127.0.0.1:4222 ./gradlew -q :examples:calendar:run --args=/tmp/calendar.db
```

Without `NATS_URL` an app stays alone. The tests need `nats-server` on the `PATH`:
`./gradlew :examples:calendar:test`.

## The exchange's traps

| Trap | Here |
|---|---|
| Saved, but not announced | Covered: sent after the restart |
| A reader was down, or is new | Covered: reads on from its number, or from 1, as long as the stream keeps every message |
| A store restored from a backup | `people`: noticed at the next connection, and it stops announcing. `calendar`: by the design it reads again from its older number; not tested |
| A reader stuck on one message | A message it cannot read stops `calendar`'s reading with an error; nobody is told |
| Two changes to one thing at once | Not covered: only `people` changes a birthday |
| Asking all apps, and other people's apps | Not covered: nothing is asked, and there are no permissions |

## Learned

- The one number needs a single writer per stream and a list without gaps. A Postgres sequence
  leaves gaps.
- Retry only the refusal that is expected. A loop that retried every one hid a wrong setting.
- What the client does unexpectedly stands as a comment at the line it concerns.
