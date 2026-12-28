package examples.appointments

/**
 * What has to be sent, by id, so that a broker that holds [theirs] holds [ours]. A thing that is
 * unknown here was made after the backup this app was restored from, and is sent as deleted.
 *
 * Throws [IllegalStateException] when nothing is stored here and the broker has something: with a
 * wrong file, every reader's copy would be deleted.
 */
fun difference(ours: List<Change>, theirs: Map<String, Appointment?>): Map<String, Appointment?> {
    check(ours.isNotEmpty() || theirs.isEmpty()) {
        "Nothing is stored here, but the broker has ${theirs.size} appointments"
    }
    val known = ours.associate { it.id to it.appointment }
    val unknown = theirs.filter { (id, appointment) -> id !in known && appointment != null }
    val changed = known.filter { (id, appointment) ->
        id !in theirs || theirs[id] != appointment
    }
    return unknown.mapValues { null } + changed
}
