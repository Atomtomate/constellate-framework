# Apps over a broker

Two pairs of apps, one for each way to announce changes. Take the second, unless readers need every
step.

| | `people` and `calendar` | `appointments` and `agenda` |
|---|---|---|
| The app keeps | every change, in a numbered list | only the newest state of each thing |
| A reader gets | every change, once, in order | the newest state of everything, then what changes |
| After a restored backup | the app notices, and stops announcing | both sides repair themselves |

`connection` holds what all four share: waiting for a broker that is away.

## The first pair: every change

`people` keeps names and birthdays and announces each change. `calendar` shows the birthdays, and
catches up on what it missed. Each runs alone, and neither compiles against the other: they share
the message below, and `connection`. It is a trial for the shared design's
[exchange](https://github.com/Atomtomate/constellate/blob/main/docs/design/exchange.md): copy from
it, but do not depend on it.

### The idea: one number

`people` saves a birthday and an entry in its numbered list of changes in one transaction. The
broker (NATS with JetStream) takes change n only as message n of the stream, so both count alike.

- `people` does not note what it has sent. It asks the broker for its last number, compares that
  message, random mark included, with its own change of that number, and sends what comes after.
- `calendar` saves the last number together with the birthday, and reads on from there.

The message, on the subject `people.birthday`, is this trial's own:
`{"number": 3, "mark": "9F2C…", "name": "Ada", "birthday": "1990-05-01"}`

### Where things are

| Place in an app | `people` | `calendar` |
|---|---|---|
| Database | `PeopleStore.kt` | `CalendarStore.kt` |
| Message | `Announce.kt` | `Follow.kt` |
| Interface, and the start | `People.kt` | `Calendar.kt` |

Core logic, the fourth place, is missing: neither app has a rule of its own. The message code calls
the store, never the other way round. The tests of both apps are in `calendar`.

### Copy from it

- An app that announces: the change saved in one transaction with the data, and `announce`.
- An app that reads: the number saved in one transaction with the data, and `follow`. Another reader
  needs a store of its own and a line in `settings.gradle.kts`; `people` does not change.
- Not the message, whose format is still open, nor `System.err` as the only report of a failure.

## The second pair: the newest state

`appointments` announces, `agenda` reads. They have no `main`: the first pair shows how an app is
started. The way is known as
[event-carried state transfer](https://martinfowler.com/articles/201701-event-driven.html), read from
a log by the newest message of each key, as in
[Kafka's compacted topics](https://kafka.apache.org/documentation/#compaction) and
[NATS's key-value store](https://github.com/nats-io/nats-architecture-and-design/blob/main/adr/ADR-8.md).

Each appointment has a subject of its own, `appointment.<id>`. The message is its newest state,
`{"title": "Dentist", "day": "2030-01-01"}`, or empty once it is deleted.

- `appointments` compares, then sends: at each connection it reads the newest message of everything
  and sends what differs from its own file (`Difference.kt`). Then it sends each new change.
- `agenda` reads the newest message of everything at each connection, and saves no position. A saved
  position is wrong without notice once the broker is restored from an older copy.

What the trial found:

- A restored app's older data wins at once, and what was newer stays only in the broker's older
  messages. How many things differed is in the app's log.
- Deletions have to be kept, as a row without content and as an empty message. Otherwise a reader
  that was off never hears of them.
- An app whose file is empty stops announcing, since it would delete everybody's copies. A wrong
  file that is not empty is not noticed: two copies of one app on different files overwrite each
  other.
- Not healed: a thing that the restored app and the broker both lost stays with the readers. An app
  whose file is replaced while it runs has to be restarted.
- Each lost connection has to be a new start, though the client reconnects by itself.
- A stream replaced while the broker keeps running is noticed by the app only at its next change.
- NATS's key-value store would do as well: it passed the same tests with about as much code. It keeps
  at most 64 versions of a thing, though, and the shared design leans towards keeping every message.
  Its reader also took about 30 seconds, not one, to notice a stream replaced under a running broker.
- 10,000 things are read in about 0.1 seconds. Far more would need another way.

## Run the first pair

Install the broker with `go install github.com/nats-io/nats-server/v2@v2.15.4`, which puts it into
`$(go env GOPATH)/bin`. Then, with one terminal for each:

```
nats-server -js -sd /tmp/nats

# then type: Ada 1990-05-01
NATS_URL=nats://127.0.0.1:4222 ./gradlew -q :examples:people:run --args=/tmp/people.db

NATS_URL=nats://127.0.0.1:4222 ./gradlew -q :examples:calendar:run --args=/tmp/calendar.db
```

Without `NATS_URL` an app stays alone. The tests need `nats-server` on the `PATH`:
`./gradlew :examples:calendar:test :examples:agenda:test`.

## The exchange's traps, in the first pair

| Trap | Here |
|---|---|
| Saved, but not announced | Covered: sent after the restart |
| A reader was down, or is new | Covered: reads on from its number, or from 1. The stream has no limits |
| A store restored from a backup | `people`: noticed at the next connection, and it stops announcing. `calendar`: by the design it reads again from its older number; not tested |
| A reader stuck on one message | A message it cannot read stops `calendar`'s reading with an error; nobody is told |
| Two changes to one thing at once | Not covered: only `people` changes a birthday |
| Asking all apps, and other people's apps | Not covered: nothing is asked, and there are no permissions |

## Learned

- The one number needs a single writer per stream and a list without gaps. A Postgres sequence
  leaves gaps.
- Retry only the refusal that is expected. A loop that retried every one hid a wrong setting.
- What the client does unexpectedly stands as a comment at the line it concerns.
