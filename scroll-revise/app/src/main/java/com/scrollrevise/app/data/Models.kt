package com.scrollrevise.app.data

/** One thing that can pop up between Shorts. [id] is unique across all packs ("packId/cardId"). */
sealed class Card {
    abstract val id: String
    abstract val packId: String
}

/** A small piece of information: you read it, then tap it away. */
data class InfoCard(
    override val id: String,
    override val packId: String,
    val title: String?,
    val text: String,
    /** Optional picture/animated GIF, as "asset:path" or "file:/absolute/path". */
    val image: String? = null,
) : Card()

/**
 * A question you have to answer before you get back to your Shorts.
 * If [choices] is empty it's a typed answer, marked against [accepted].
 */
data class QuestionCard(
    override val id: String,
    override val packId: String,
    val prompt: String,
    val choices: List<String>,
    val correctChoice: Int,
    val accepted: List<String>,
    val explanation: String?,
    /** Turn off typo tolerance (e.g. when "neuron" must not pass for "neutron"). */
    val strict: Boolean,
    /** The info card this question tests (the nearest one before it, unless the pack says otherwise). */
    val infoId: String? = null,
    val image: String? = null,
) : Card() {
    val isMultipleChoice: Boolean get() = choices.isNotEmpty()

    /** The answer shown to the user when they get it wrong. */
    val displayAnswer: String
        get() = if (isMultipleChoice) choices[correctChoice] else accepted.first()
}

/** A subject: an ordered list of cards. Earlier cards are introduced first. */
data class Pack(
    val id: String,
    val name: String,
    val description: String,
    val cards: List<Card>,
    val builtIn: Boolean,
)
