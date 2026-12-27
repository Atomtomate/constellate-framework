# Two apps over a broker

`people` keeps names and birthdays and announces each change. `calendar` shows the birthdays, and
catches up on what it missed. Each runs alone, and neither compiles against the other: they share
only the message below. It is a trial for the shared design's
[exchange](https://github.com/Atomtomate/constellate/blob/main/docs/design/exchange.md), not the
framework's broker code, and no app builds on it.

## The idea: one number

`people` saves a birthday and an entry in its numbered list of changes in one transaction. The broker
(NATS with JetStream) takes change n only as message n of the stream, so both count alike.

- `people` does not note what it has sent. It asks the broker for its last number, compares that
  message with its own change of that number, and sends what comes after.
- `calendar` saves the last number together with the birthday, and reads on from there.

The message, on the subject `people.birthday`, is this trial's own:
`{"number": 3, "name": "Ada", "birthday": "1990-05-01"}`

## Run it

```
go install github.com/nats-io/nats-server/v2@v2.15.4      # into $(go env GOPATH)/bin
nats-server -js -sd /tmp/nats
export NATS_URL=nats://127.0.0.1:4222                     # unset: the app stays alone
./gradlew -q :examples:people:run --args=/tmp/people.db   # then type: Ada 1990-05-01
./gradlew -q :examples:calendar:run --args=/tmp/calendar.db
```

The tests need `nats-server` on the `PATH`: `./gradlew :examples:calendar:test`.

## The exchange's traps

| Trap | Here |
|---|---|
| Saved, but not announced | Covered: sent after the restart |
| A reader was down, or is new | Covered: reads on from its number, or from 1 |
| A store restored from a backup | `people`: noticed at the next connection, and it stops announcing. `calendar`: by the design it reads again from its older number; not tested |
| A reader stuck on one message | A message it cannot read stops `calendar`'s reading with an error; nobody is told |
| Two changes to one thing at once | Not covered: only `people` changes a birthday |
| Asking all apps, and other people's apps | Not covered: nothing is asked, and there are no permissions |

## Learned

- The one number needs a single writer per stream and a list without gaps. A Postgres sequence
  leaves gaps.
- Retry only the refusal that is expected. A loop that retried every one hid a wrong setting.
- After a lost connection the client's reader stays silent for long, so `calendar` starts a new one.
- In Kotlin a timeout is an `IllegalStateException`: a test for one must look at its message.
