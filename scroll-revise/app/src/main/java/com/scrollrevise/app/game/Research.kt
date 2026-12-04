package com.scrollrevise.app.game

/**
 * The three research currencies, one per subject. You only earn them by answering questions, and
 * every building, upgrade and research costs exactly one of them, so revising is what drives the base.
 * Over the whole game each is needed about equally (see docs/balance.md); each world leans on the
 * subject that fits it.
 */
enum class Research(val label: String, val subjectPrefix: String, val subjectName: String, val look: String) {
    BITS("Bits", "Computer Science", "Computer Science", "cyan data cubes"),
    SPARKS("Sparks", "Physics", "Physics", "golden energy orbs"),
    PROOFS("Proofs", "Maths", "Maths", "violet crystals");

    companion object {
        fun forSubject(subject: String): Research? = entries.firstOrNull { subject.startsWith(it.subjectPrefix) }
    }
}
