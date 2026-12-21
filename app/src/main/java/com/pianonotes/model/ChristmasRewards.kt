package com.pianonotes.model

enum class OrnamentZone {
    /** Placed inside the centered tree silhouette (uses tree-relative horizontal scaling). */
    ON_TREE,
    /** Placed across the full winter scene (gifts on the snow, sleigh, reindeer & Santa in the sky). */
    IN_SCENE
}

/**
 * 24-stage streak-based Christmas scene progression (Advent-style 1..24!):
 * - Steps 1..12: Decorate the Christmas tree up to the golden top star
 * - Steps 13..17: Gifts, plush bear, toy train, and snowman at the foot of the tree
 * - Step 18: Santa's Sleigh arrives
 * - Steps 19..22: 4 Reindeer hitch up across the starry sky
 * - Step 23: Christmas Elf with gift sack
 * - Step 24: Grand Finale — Santa Claus himself!
 *
 * Missing a note resets the scene back to 0!
 */
data class ChristmasOrnament(
    val id: String,
    val titleFr: String,
    val emoji: String,
    val requiredStreak: Int,
    val treeXFraction: Float,
    val treeYFraction: Float,
    val zone: OrnamentZone,
    val descriptionFr: String
)

data class ElfRank(
    val titleFr: String,
    val emoji: String,
    val minBestDecorations: Int
)

object ChristmasRewards {

    val ornaments: List<ChristmasOrnament> = listOf(
        // --- Steps 1..12: Decorating the Christmas Tree ---
        ChristmasOrnament(
            id = "red_bauble",
            titleFr = "Boule Rubis",
            emoji = "🔴",
            requiredStreak = 1,
            treeXFraction = 0.36f,
            treeYFraction = 0.74f,
            zone = OrnamentZone.ON_TREE,
            descriptionFr = "1 note réussie : ta 1ʳᵉ boule brillante !"
        ),
        ChristmasOrnament(
            id = "gold_bauble",
            titleFr = "Boule Dorée",
            emoji = "🟡",
            requiredStreak = 2,
            treeXFraction = 0.64f,
            treeYFraction = 0.73f,
            zone = OrnamentZone.ON_TREE,
            descriptionFr = "2 notes de suite : une boule d'or !"
        ),
        ChristmasOrnament(
            id = "candy_cane",
            titleFr = "Sucre d'Orge",
            emoji = "🍬",
            requiredStreak = 3,
            treeXFraction = 0.50f,
            treeYFraction = 0.69f,
            zone = OrnamentZone.ON_TREE,
            descriptionFr = "3 notes de suite : un sucre d'orge croquant !"
        ),
        ChristmasOrnament(
            id = "golden_bell",
            titleFr = "Clochette d'Or",
            emoji = "🔔",
            requiredStreak = 4,
            treeXFraction = 0.39f,
            treeYFraction = 0.60f,
            zone = OrnamentZone.ON_TREE,
            descriptionFr = "4 notes de suite : elle tinte sur le sapin !"
        ),
        ChristmasOrnament(
            id = "magic_snowflake",
            titleFr = "Flocon Magique",
            emoji = "❄️",
            requiredStreak = 5,
            treeXFraction = 0.61f,
            treeYFraction = 0.59f,
            zone = OrnamentZone.ON_TREE,
            descriptionFr = "5 notes de suite : un flocon scintillant !"
        ),
        ChristmasOrnament(
            id = "red_ribbon",
            titleFr = "Nœud Rouge",
            emoji = "🎀",
            requiredStreak = 6,
            treeXFraction = 0.50f,
            treeYFraction = 0.53f,
            zone = OrnamentZone.ON_TREE,
            descriptionFr = "6 notes de suite : un joli ruban festif !"
        ),
        ChristmasOrnament(
            id = "christmas_stocking",
            titleFr = "Chaussette de Noël",
            emoji = "🧦",
            requiredStreak = 7,
            treeXFraction = 0.41f,
            treeYFraction = 0.46f,
            zone = OrnamentZone.ON_TREE,
            descriptionFr = "7 notes de suite : prête pour les surprises !"
        ),
        ChristmasOrnament(
            id = "candle",
            titleFr = "Bougie Scintillante",
            emoji = "🕯️",
            requiredStreak = 8,
            treeXFraction = 0.59f,
            treeYFraction = 0.45f,
            zone = OrnamentZone.ON_TREE,
            descriptionFr = "8 notes de suite : une douce lumière !"
        ),
        ChristmasOrnament(
            id = "gingerbread",
            titleFr = "Pain d'Épices",
            emoji = "🍪",
            requiredStreak = 9,
            treeXFraction = 0.50f,
            treeYFraction = 0.39f,
            zone = OrnamentZone.ON_TREE,
            descriptionFr = "9 notes de suite : un biscuit de Noël !"
        ),
        ChristmasOrnament(
            id = "blue_bauble",
            titleFr = "Boule Saphir",
            emoji = "🔵",
            requiredStreak = 10,
            treeXFraction = 0.44f,
            treeYFraction = 0.31f,
            zone = OrnamentZone.ON_TREE,
            descriptionFr = "10 notes de suite : éclat bleu d'hiver !"
        ),
        ChristmasOrnament(
            id = "little_angel",
            titleFr = "Petit Ange",
            emoji = "👼",
            requiredStreak = 11,
            treeXFraction = 0.56f,
            treeYFraction = 0.30f,
            zone = OrnamentZone.ON_TREE,
            descriptionFr = "11 notes de suite : un ange musicien !"
        ),
        ChristmasOrnament(
            id = "top_star",
            titleFr = "Étoile du Sapin",
            emoji = "🌟",
            requiredStreak = 12,
            treeXFraction = 0.50f,
            treeYFraction = 0.11f,
            zone = OrnamentZone.ON_TREE,
            descriptionFr = "12 notes de suite : le sapin est illuminé !"
        ),

        // --- Steps 13..17: Gifts & Snowman at the foot of the tree ---
        ChristmasOrnament(
            id = "gift_left",
            titleFr = "Cadeau Rouge",
            emoji = "🎁",
            requiredStreak = 13,
            treeXFraction = 0.30f,
            treeYFraction = 0.87f,
            zone = OrnamentZone.IN_SCENE,
            descriptionFr = "13 notes de suite : 1er cadeau rouge au pied du sapin !"
        ),
        ChristmasOrnament(
            id = "gift_right",
            titleFr = "Cadeau Bleu",
            emoji = "🎁",
            requiredStreak = 14,
            treeXFraction = 0.69f,
            treeYFraction = 0.87f,
            zone = OrnamentZone.IN_SCENE,
            descriptionFr = "14 notes de suite : un 2e cadeau au ruban argent !"
        ),
        ChristmasOrnament(
            id = "gift_green",
            titleFr = "Cadeau Émeraude",
            emoji = "🎁",
            requiredStreak = 15,
            treeXFraction = 0.19f,
            treeYFraction = 0.88f,
            zone = OrnamentZone.IN_SCENE,
            descriptionFr = "15 notes de suite : un grand paquet vert sous le sapin !"
        ),
        ChristmasOrnament(
            id = "gift_gold",
            titleFr = "Cadeau Doré",
            emoji = "🎁",
            requiredStreak = 16,
            treeXFraction = 0.81f,
            treeYFraction = 0.88f,
            zone = OrnamentZone.IN_SCENE,
            descriptionFr = "16 notes de suite : un paquet d'or au pied du sapin !"
        ),
        ChristmasOrnament(
            id = "snowman",
            titleFr = "Bonhomme de Neige",
            emoji = "⛄",
            requiredStreak = 17,
            treeXFraction = 0.10f,
            treeYFraction = 0.77f,
            zone = OrnamentZone.IN_SCENE,
            descriptionFr = "17 notes de suite : il t'applaudit à côté du sapin !"
        ),

        // --- Step 18: Santa's Sleigh ---
        ChristmasOrnament(
            id = "santa_sleigh",
            titleFr = "Grand Traîneau",
            emoji = "🛷",
            requiredStreak = 18,
            treeXFraction = 0.55f,
            treeYFraction = 0.55f,
            zone = OrnamentZone.IN_SCENE,
            descriptionFr = "18 notes de suite : le grand traîneau rouge et or arrive !"
        ),

        // --- Steps 19..22: The 4 Reindeer hitched to the sleigh ---
        ChristmasOrnament(
            id = "reindeer_1",
            titleFr = "Renne Éclair",
            emoji = "🦌",
            requiredStreak = 19,
            treeXFraction = 0.72f,
            treeYFraction = 0.55f,
            zone = OrnamentZone.IN_SCENE,
            descriptionFr = "19 notes de suite : 1er renne attelé au traîneau !"
        ),
        ChristmasOrnament(
            id = "reindeer_2",
            titleFr = "Renne Comète",
            emoji = "🦌",
            requiredStreak = 20,
            treeXFraction = 0.79f,
            treeYFraction = 0.50f,
            zone = OrnamentZone.IN_SCENE,
            descriptionFr = "20 notes de suite : 2e renne attelé aux rênes d'or !"
        ),
        ChristmasOrnament(
            id = "reindeer_3",
            titleFr = "Renne Tonnerre",
            emoji = "🦌",
            requiredStreak = 21,
            treeXFraction = 0.86f,
            treeYFraction = 0.44f,
            zone = OrnamentZone.IN_SCENE,
            descriptionFr = "21 notes de suite : 3e renne dans l'attelage !"
        ),
        ChristmasOrnament(
            id = "reindeer_rudolph",
            titleFr = "Rudolphe au Nez Rouge",
            emoji = "🦌",
            requiredStreak = 22,
            treeXFraction = 0.93f,
            treeYFraction = 0.37f,
            zone = OrnamentZone.IN_SCENE,
            descriptionFr = "22 notes de suite : Rudolphe guide tout l'attelage !"
        ),

        // --- Step 23: Christmas Elf inside the sleigh ---
        ChristmasOrnament(
            id = "music_elf",
            titleFr = "Lutin dans le Traîneau",
            emoji = "🧝",
            requiredStreak = 23,
            treeXFraction = 0.52f,
            treeYFraction = 0.52f,
            zone = OrnamentZone.IN_SCENE,
            descriptionFr = "23 notes de suite : le lutin monte dans le traîneau !"
        ),

        // --- Step 24: GRAND FINALE — Santa Claus inside the sleigh! ---
        ChristmasOrnament(
            id = "santa_claus",
            titleFr = "Le Père Noël !",
            emoji = "🎅",
            requiredStreak = 24,
            treeXFraction = 0.58f,
            treeYFraction = 0.50f,
            zone = OrnamentZone.IN_SCENE,
            descriptionFr = "24 notes de suite : le Père Noël tient les rênes !"
        )
    )

    val maxDecorations: Int = ornaments.size // 24 stages!

    val ranks: List<ElfRank> = listOf(
        ElfRank("Petit Flocon", "❄️", 0),
        ElfRank("Lutin Apprenti", "🎄", 6),
        ElfRank("Décorateur du Sapin", "🌟", 12),
        ElfRank("Ami des Rennes", "🦌", 18),
        ElfRank("Virtuose du Père Noël", "🎅", 24)
    )

    fun activeOrnaments(decorationCount: Int): List<ChristmasOrnament> =
        ornaments.take(decorationCount.coerceIn(0, maxDecorations))

    fun nextOrnament(decorationCount: Int): ChristmasOrnament? =
        ornaments.getOrNull(decorationCount.coerceAtLeast(0))

    fun ornamentAddedAt(newDecorationCount: Int): ChristmasOrnament? =
        if (newDecorationCount in 1..maxDecorations) ornaments[newDecorationCount - 1] else null

    fun rankForBestDecorations(bestDecorations: Int): ElfRank =
        ranks.lastOrNull { bestDecorations >= it.minBestDecorations } ?: ranks.first()

    /**
     * Advances the 24-stage Christmas scene on a correct note, or resets everything to 0 on a mistake.
     * Once all 24 stages are reached (Santa Claus illuminated), every subsequent consecutive correct
     * note increments [SceneProgress.santaGlowLevel] (1, 2, 3...) to intensify Santa & sleigh's glow.
     */
    fun advanceScene(
        currentDecorations: Int,
        currentSantaGlowLevel: Int,
        isCorrect: Boolean
    ): SceneProgress {
        if (!isCorrect) {
            return SceneProgress(
                decorations = 0,
                santaGlowLevel = 0,
                addedOrnament = null
            )
        }
        val clampedCurrent = currentDecorations.coerceIn(0, maxDecorations)
        return if (clampedCurrent < maxDecorations) {
            val next = clampedCurrent + 1
            SceneProgress(
                decorations = next,
                santaGlowLevel = 0,
                addedOrnament = ornamentAddedAt(next)
            )
        } else {
            SceneProgress(
                decorations = maxDecorations,
                santaGlowLevel = currentSantaGlowLevel.coerceAtLeast(0) + 1,
                addedOrnament = null
            )
        }
    }
}

data class SceneProgress(
    val decorations: Int,
    val santaGlowLevel: Int,
    val addedOrnament: ChristmasOrnament?
)

