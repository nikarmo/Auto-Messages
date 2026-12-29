package io.github.nikarmo.automessages.core

/** Remembers what the car has already been told, so that a message is announced once. */
class Conversations {
    class Conversation(var latest: Incoming) {
        /** Messages for the car, oldest first. */
        val unread = mutableListOf<Message>()
        internal var seen: Set<Message> = emptySet()
    }

    enum class Change {
        /** There is something new to announce. */
        NEW,

        /** The messenger only refreshed its notification. */
        SAME,

        /** The user has already answered, in the car or on the phone. */
        ANSWERED,
    }

    private val all = LinkedHashMap<String, Conversation>()

    operator fun get(key: String): Conversation? = all[key]

    /** Takes note of a notification from before the drive without announcing it. */
    fun skip(incoming: Incoming) {
        all[incoming.key] = Conversation(incoming).apply { seen = incoming.messages.toSet() }
    }

    /** @param since start of the drive: older messages in a conversation seen for the first time are its history */
    fun add(incoming: Incoming, since: Long): Change {
        val known = all[incoming.key]
        val conversation = known ?: Conversation(incoming).also { all[incoming.key] = it }
        conversation.latest = incoming
        if (incoming.messages.isEmpty()) {
            conversation.unread.clear()
            return Change.ANSWERED
        }
        val new = when {
            known == null -> incoming.messages.filter { it.time > since }.ifEmpty { incoming.messages.takeLast(1) }
            incoming.styled -> incoming.messages.filter { it !in known.seen }
            // Without times of its own the same text is taken for a refresh, e.g. after a reply.
            else -> incoming.messages.filter { m -> known.seen.none { it.sender == m.sender && it.text == m.text } }
        }
        conversation.seen = incoming.messages.toSet()
        if (new.isEmpty()) return Change.SAME
        conversation.unread += new
        while (conversation.unread.size > MOST_UNREAD) conversation.unread.removeAt(0)
        return Change.NEW
    }

    /** Heard or answered: next time only newer messages are announced. */
    fun read(key: String) {
        all[key]?.unread?.clear()
    }

    /** The messenger took its notification away. The way to reply stays, as the car may still be reading the message out. */
    fun removed(key: String) {
        val conversation = all[key] ?: return
        conversation.unread.clear()
        if (!conversation.latest.styled) conversation.seen = emptySet()
    }

    fun clear() = all.clear()

    private companion object {
        const val MOST_UNREAD = 10
    }
}
