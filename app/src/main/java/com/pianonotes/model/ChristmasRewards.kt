package com.pianonotes.model

/**
 * Playful Christmas reward system:
 * Children collect "Étoiles de Noël" on every correct note and challenge completion
 * to unlock 12 festive ornaments placed directly on their interactive Christmas tree,
 * while climbing cheerful elf musician ranks!
 */
data class ChristmasOrnament(
    val id: String,
    val titleFr: String,
    val emoji: String,
    val requiredStars: Int,
    val treeXFraction: Float,
    val treeYFraction: Float,
    val descriptionFr: String
)

data class ElfRank(
    val titleFr: String,
    val emoji: String,
    val minStars: Int
)

object ChristmasRewards {

    val ornaments: List<ChristmasOrnament> = listOf(
        ChristmasOrnament(
            id = "red_bauble",
            titleFr = "Boule Rubis",
            emoji = "🔴",
            requiredStars = 3,
            treeXFraction = 0.37f,
            treeYFraction = 0.72f,
            descriptionFr = "Ta toute première boule brillante !"
        ),
        ChristmasOrnament(
            id = "candy_cane",
            titleFr = "Sucre d'Orge",
            emoji = "🍬",
            requiredStars = 8,
            treeXFraction = 0.63f,
            treeYFraction = 0.70f,
            descriptionFr = "Un sucre d'orge croquant pour ton sapin."
        ),
        ChristmasOrnament(
            id = "golden_bell",
            titleFr = "Clochette d'Or",
            emoji = "🔔",
            requiredStars = 15,
            treeXFraction = 0.50f,
            treeYFraction = 0.62f,
            descriptionFr = "Elle tinte à chaque belle note !"
        ),
        ChristmasOrnament(
            id = "magic_snowflake",
            titleFr = "Flocon Magique",
            emoji = "❄️",
            requiredStars = 25,
            treeXFraction = 0.40f,
            treeYFraction = 0.54f,
            descriptionFr = "Un flocon scintillant venu du Pôle Nord."
        ),
        ChristmasOrnament(
            id = "christmas_stocking",
            titleFr = "Chaussette de Noël",
            emoji = "🧦",
            requiredStars = 40,
            treeXFraction = 0.61f,
            treeYFraction = 0.52f,
            descriptionFr = "Prête à accueillir les surprises !"
        ),
        ChristmasOrnament(
            id = "surprise_gift",
            titleFr = "Cadeau Surprise",
            emoji = "🎁",
            requiredStars = 60,
            treeXFraction = 0.30f,
            treeYFraction = 0.87f,
            descriptionFr = "Un beau paquet déposé au pied du sapin."
        ),
        ChristmasOrnament(
            id = "snowman",
            titleFr = "Bonhomme de Neige",
            emoji = "⛄",
            requiredStars = 85,
            treeXFraction = 0.72f,
            treeYFraction = 0.87f,
            descriptionFr = "Il applaudit tes séries de notes !"
        ),
        ChristmasOrnament(
            id = "little_reindeer",
            titleFr = "Petit Renne",
            emoji = "🦌",
            requiredStars = 115,
            treeXFraction = 0.43f,
            treeYFraction = 0.39f,
            descriptionFr = "Rudolphe adore t'écouter au piano."
        ),
        ChristmasOrnament(
            id = "gingerbread",
            titleFr = "Pain d'Épices",
            emoji = "🍪",
            requiredStars = 150,
            treeXFraction = 0.58f,
            treeYFraction = 0.37f,
            descriptionFr = "Un délicieux biscuit de Noël !"
        ),
        ChristmasOrnament(
            id = "music_elf",
            titleFr = "Lutin Musicien",
            emoji = "🧝",
            requiredStars = 195,
            treeXFraction = 0.50f,
            treeYFraction = 0.46f,
            descriptionFr = "Le meilleur ami des petits pianistes."
        ),
        ChristmasOrnament(
            id = "santa_sleigh",
            titleFr = "Traîneau Magique",
            emoji = "🛷",
            requiredStars = 250,
            treeXFraction = 0.50f,
            treeYFraction = 0.27f,
            descriptionFr = "En route pour le grand concert du 24 !"
        ),
        ChristmasOrnament(
            id = "top_star",
            titleFr = "Grande Étoile du Sapin",
            emoji = "🌟",
            requiredStars = 320,
            treeXFraction = 0.50f,
            treeYFraction = 0.11f,
            descriptionFr = "La couronne d'or tout en haut du sapin !"
        )
    )

    val ranks: List<ElfRank> = listOf(
        ElfRank("Petit Flocon", "❄️", 0),
        ElfRank("Lutin Apprenti", "🎄", 15),
        ElfRank("Lutin Mélodiste", "🔔", 50),
        ElfRank("Chef d'Orchestre de Noël", "🦌", 120),
        ElfRank("Virtuose du Père Noël", "🎅", 250)
    )

    fun unlockedOrnaments(totalStars: Int): List<ChristmasOrnament> =
        ornaments.filter { totalStars >= it.requiredStars }

    fun nextLockedOrnament(totalStars: Int): ChristmasOrnament? =
        ornaments.firstOrNull { totalStars < it.requiredStars }

    fun newlyUnlockedOrnaments(previousStars: Int, newStars: Int): List<ChristmasOrnament> =
        ornaments.filter { it.requiredStars in (previousStars + 1)..newStars }

    fun rankForStars(totalStars: Int): ElfRank =
        ranks.lastOrNull { totalStars >= it.minStars } ?: ranks.first()

    /**
     * Bonus Christmas stars earned at the end of a session (in addition to 1 star per correct note).
     */
    fun sessionBonusStars(
        mode: GameMode,
        difficulty: DifficultyLevel,
        roundStars: Int,
        correctCount: Int
    ): Int {
        if (correctCount <= 0) return 0
        val modeBonus = when (mode) {
            GameMode.FREE_PRACTICE -> if (correctCount >= 10) 3 else 0
            GameMode.TIMED_60S, GameMode.SPRINT_15_NOTES -> when (roundStars) {
                3 -> 12
                2 -> 6
                else -> 3
            }
        }
        val difficultyBonus = when (difficulty) {
            DifficultyLevel.LEVEL_1_TREBLE_NATURAL -> 0
            DifficultyLevel.LEVEL_2_TWO_OCTAVES_NATURAL -> 2
            DifficultyLevel.LEVEL_3_TREBLE_ACCIDENTALS -> 3
            DifficultyLevel.LEVEL_4_TWO_OCTAVES_ACCIDENTALS -> 5
        }
        return modeBonus + if (correctCount >= 5) difficultyBonus else 0
    }
}
