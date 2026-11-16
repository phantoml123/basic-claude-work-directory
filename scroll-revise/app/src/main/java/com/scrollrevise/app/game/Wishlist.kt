package com.scrollrevise.app.game

/**
 * Something you're saving up for, put on your list from the tech tree, the build tray or a building's card: a tech to
 * research ([KIND_TECH], [id] the tech), a building to build ([KIND_BUILD], [id] its type; done once you have more than
 * [have] of them) or an upgrade ([KIND_UPGRADE], [id] the building's id; done once it reaches [level]). The Study panel
 * shows the list with what each costs against what you have, so you can see when something's ready.
 */
data class Wish(val kind: String, val world: String, val id: String, val level: Int = 0, val have: Int = 0) {
    companion object {
        const val KIND_TECH = "tech"
        const val KIND_BUILD = "build"
        const val KIND_UPGRADE = "upgrade"
    }
}

/** What a wish is, for the list: its name, its picture's building type or tech, what it costs now, and whether it's ready. */
data class WishView(val wish: Wish, val name: String, val thumbType: String?, val tech: Tech?, val cost: Cost?, val ready: Boolean)

/** The wish list's rules: adding and removing, what each costs, and taking off what's been done. */
object Wishlist {
    fun techWish(w: WorldEngine, t: Tech) = Wish(Wish.KIND_TECH, w.def.id, t.id)
    fun buildWish(w: WorldEngine, type: BuildingType) =
        Wish(Wish.KIND_BUILD, w.def.id, type.id, have = w.state.buildings.count { it.type == type.id })
    fun upgradeWish(w: WorldEngine, p: Placed) = Wish(Wish.KIND_UPGRADE, w.def.id, p.id.toString(), level = p.level + 1)

    /** Is it on the list already (the same tech, building type, or building)? */
    fun has(game: GameState, wish: Wish) = game.wishes.any { it.kind == wish.kind && it.world == wish.world && it.id == wish.id }

    /** Put it on the list, or take it off if it's there. Returns true if it's now on the list. */
    fun toggle(game: GameState, wish: Wish): Boolean {
        val there = game.wishes.firstOrNull { it.kind == wish.kind && it.world == wish.world && it.id == wish.id }
        if (there != null) {
            game.wishes.remove(there)
            return false
        }
        game.wishes += wish
        return true
    }

    fun view(engine: GameEngine, wish: Wish): WishView? {
        if (wish.world !in engine.game.worlds) return null
        val w = engine.world(wish.world)
        return when (wish.kind) {
            Wish.KIND_TECH -> {
                val t = w.def.techs.firstOrNull { it.id == wish.id } ?: return null
                val cost = w.techCost(t)
                WishView(wish, t.name, t.unlocksBuilding, t, cost, w.techAvailable(t) && w.canAfford(cost))
            }
            Wish.KIND_BUILD -> {
                val type = MoonData.buildings.firstOrNull { it.id == wish.id } ?: return null
                val cost = w.buildCost(type)
                WishView(wish, type.name, type.id, null, cost, w.isUnlocked(type) && w.canAfford(cost))
            }
            Wish.KIND_UPGRADE -> {
                val p = w.state.buildings.firstOrNull { it.id.toString() == wish.id } ?: return null
                val type = MoonData.building(p.type)
                val cost = w.upgradeCost(p)
                WishView(wish, "${type.name} to level ${wish.level}", type.id, null, cost, cost != null && w.canAfford(cost))
            }
            else -> null
        }
    }

    /** Has it been done (or can it no longer be: the building's gone, the world's not yours)? */
    fun done(engine: GameEngine, wish: Wish): Boolean {
        if (wish.world !in engine.game.worlds) return true
        val w = engine.world(wish.world)
        return when (wish.kind) {
            Wish.KIND_TECH -> wish.id in w.state.techs || w.def.techs.none { it.id == wish.id }
            Wish.KIND_BUILD -> w.state.buildings.count { it.type == wish.id } > wish.have
            Wish.KIND_UPGRADE -> w.state.buildings.firstOrNull { it.id.toString() == wish.id }?.let { it.level >= wish.level } ?: true
            else -> true
        }
    }

    /** Take off everything that's been done. Returns the names of what was. */
    fun prune(engine: GameEngine): List<String> {
        val gone = engine.game.wishes.filter { done(engine, it) }
        if (gone.isEmpty()) return emptyList()
        val names = gone.mapNotNull { wish ->
            when (wish.kind) {
                Wish.KIND_TECH -> engine.game.worlds[wish.world]?.let { Worlds.get(wish.world).techs.firstOrNull { it.id == wish.id }?.name }
                Wish.KIND_BUILD -> MoonData.buildings.firstOrNull { it.id == wish.id }?.name
                else -> null
            }
        }
        engine.game.wishes.removeAll(gone.toSet())
        return names
    }
}
