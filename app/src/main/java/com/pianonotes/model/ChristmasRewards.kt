package com.pianonotes.model

/**
 * Streak-based Christmas tree reward system:
 * Each consecutive correct note hangs 1 new ornament on the tree (1..12).
 * Missing a note resets the tree decorations back to 0!
 */
data class ChristmasOrnament(
    val id: String,
    val titleFr: String,
    val emoji: String,
    val requiredStreak: Int,
    val treeXFraction: Float,
    val treeYFraction: Float,
    val descriptionFr: String
)

data class ElfRank(
    val titleFr: String,
    val emoji: String,
    val minBestDecorations: Int
)

object ChristmasRewards {

    val ornaments: List<ChristmasOrnament> = listOf(
        ChristmasOrnament(
            id = "red_bauble",
            titleFr = "Boule Rubis",
            emoji = "🔴",
            requiredStreak = 1,
            treeXFraction = 0.37f,
            treeYFraction = 0.72f,
            descriptionFr = "1 note réussie : ta 1ʳᵉ boule brillante !"
        ),
        ChristmasOrnament(
            id = "candy_cane",
            titleFr = "Sucre d'Orge",
            emoji = "🍬",
            requiredStreak = 2,
            treeXFraction = 0.63f,
            treeYFraction = 0.70f,
            descriptionFr = "2 notes de suite : un sucre d'orge croquant !"
        ),
        ChristmasOrnament(
            id = "golden_bell",
            titleFr = "Clochette d'Or",
            emoji = "🔔",
            requiredStreak = 3,
            treeXFraction = 0.50f,
            treeYFraction = 0.62f,
            descriptionFr = "3 notes de suite : elle tinte sur le sapin !"
        ),
        ChristmasOrnament(
            id = "magic_snowflake",
            titleFr = "Flocon Magique",
            emoji = "❄️",
            requiredStreak = 4,
            treeXFraction = 0.40f,
            treeYFraction = 0.54f,
            descriptionFr = "4 notes de suite : un flocon scintillant !"
        ),
        ChristmasOrnament(
            id = "christmas_stocking",
            titleFr = "Chaussette de Noël",
            emoji = "🧦",
            requiredStreak = 5,
            treeXFraction = 0.61f,
            treeYFraction = 0.52f,
            descriptionFr = "5 notes de suite : prête pour les cadeaux !"
        ),
        ChristmasOrnament(
            id = "surprise_gift",
            titleFr = "Cadeau Surprise",
            emoji = "🎁",
            requiredStreak = 6,
            treeXFraction = 0.30f,
            treeYFraction = 0.87f,
            descriptionFr = "6 notes de suite : un paquet au pied du sapin !"
        ),
        ChristmasOrnament(
            id = "snowman",
            titleFr = "Bonhomme de Neige",
            emoji = "⛄",
            requiredStreak = 7,
            treeXFraction = 0.72f,
            treeYFraction = 0.87f,
            descriptionFr = "7 notes de suite : il t'applaudit !"
        ),
        ChristmasOrnament(
            id = "little_reindeer",
            titleFr = "Petit Renne",
            emoji = "🦌",
            requiredStreak = 8,
            treeXFraction = 0.43f,
            treeYFraction = 0.39f,
            descriptionFr = "8 notes de suite : Rudolphe adore t'écouter !"
        ),
        ChristmasOrnament(
            id = "gingerbread",
            titleFr = "Pain d'Épices",
            emoji = "🍪",
            requiredStreak = 9,
            treeXFraction = 0.58f,
            treeYFraction = 0.37f,
            descriptionFr = "9 notes de suite : un biscuit de Noël !"
        ),
        ChristmasOrnament(
            id = "music_elf",
            titleFr = "Lutin Musicien",
            emoji = "🧝",
            requiredStreak = 10,
            treeXFraction = 0.50f,
            treeYFraction = 0.46f,
            descriptionFr = "10 notes de suite : le lutin du piano !"
        ),
        ChristmasOrnament(
            id = "santa_sleigh",
            titleFr = "Traîneau Magique",
            emoji = "🛷",
            requiredStreak = 11,
            treeXFraction = 0.50f,
            treeYFraction = 0.27f,
            descriptionFr = "11 notes de suite : en route pour le 24 !"
        ),
        ChristmasOrnament(
            id = "top_star",
            titleFr = "Grande Étoile du Sapin",
            emoji = "🌟",
            requiredStreak = 12,
            treeXFraction = 0.50f,
            treeYFraction = 0.11f,
            descriptionFr = "12 notes de suite : ton sapin est complet !"
        )
    )

    val maxDecorations: Int = ornaments.size

    val ranks: List<ElfRank> = listOf(
        ElfRank("Petit Flocon", "❄️", 0),
        ElfRank("Lutin Apprenti", "🎄", 3),
        ElfRank("Lutin Mélodiste", "🔔", 6),
        ElfRank("Chef d'Orchestre de Noël", "🦌", 9),
        ElfRank("Virtuose du Père Noël", "🎅", 12)
    )

    fun activeOrnaments(decorationCount: Int): List<ChristmasOrnament> =
        ornaments.take(decorationCount.coerceIn(0, maxDecorations))

    fun nextOrnament(decorationCount: Int): ChristmasOrnament? =
        ornaments.getOrNull(decorationCount.coerceAtLeast(0))

    fun ornamentAddedAt(newDecorationCount: Int): ChristmasOrnament? =
        if (newDecorationCount in 1..maxDecorations) ornaments[newDecorationCount - 1] else null

    fun rankForBestDecorations(bestDecorations: Int): ElfRank =
        ranks.lastOrNull { bestDecorations >= it.minBestDecorations } ?: ranks.first()
}
