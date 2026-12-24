package com.deskling.core

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.floor
import kotlin.math.sqrt

enum class Species(val label: String, val blurb: String) {
    CAT("Cat", "Curious and cuddly"),
    FOX("Fox", "Clever and playful"),
    RED_PANDA("Red panda", "Sleepy and very fluffy"),
    SHIBA("Shiba", "Loyal and bouncy"),
    BUNNY("Bunny", "Gentle and calm"),
    RACCOON("Raccoon", "Nosy and clever"),
}

enum class LifeStage(val label: String) { BABY("Baby"), YOUNG("Young"), GROWN("Grown-up") }

enum class Mood(val label: String) {
    SLEEPING("Sleeping"),
    CELEBRATING("Celebrating!"),
    HAPPY("Happy"),
    CONTENT("Content"),
    FOCUS_BUDDY("Keeping you company"),
    BORED("A little bored"),
    SLEEPY("Sleepy"),
    RAINY("Watching the rain"),
    SNOWY("Watching the snow"),
    SUNBATHING("Sunbathing"),
}

enum class Slot(val label: String) { BED("Beds"), TOY("Toys"), NECK("Neckwear"), HEAD("Hats"), FACE("Eyewear"), BACKDROP("Rooms") }

data class ShopItem(val id: String, val name: String, val slot: Slot, val price: Int, val minLevel: Int = 1)

data class Badge(val id: String, val name: String, val description: String)

@Serializable
data class PetCounters(
    val focusSessions: Int = 0,
    val focusMinutes: Int = 0,
    val wokeOnTime: Int = 0,
    val snoozes: Int = 0,
    val pets: Int = 0,
    val treats: Int = 0,
    val plays: Int = 0,
)

@Serializable
data class PetState(
    val adopted: Boolean = false,
    val species: Species = Species.CAT,
    val name: String = "",
    val xp: Long = 0,
    val coins: Int = 0,
    /** 0..100. Drifts down when ignored but never below [PetEngine.HAPPINESS_FLOOR]. */
    val happiness: Float = 75f,
    val lastInteractionAt: Long = 0,
    val lastDecayAt: Long = 0,
    val streakDays: Int = 0,
    val bestStreak: Int = 0,
    /** ISO date of the last day with any activity. */
    val lastActiveDate: String? = null,
    val owned: Set<String> = PetEngine.STARTER_ITEMS,
    val equipped: Map<Slot, String> = PetEngine.STARTER_EQUIPPED,
    val badges: Set<String> = emptySet(),
    val counters: PetCounters = PetCounters(),
    /** ISO date the daily allowances below belong to. */
    val dailyDate: String? = null,
    val dailyPetXp: Int = 0,
    val dailyTreats: Int = 0,
    val dailyPlays: Int = 0,
    val adoptedAt: Long = 0,
)

sealed interface PetEvent {
    data class FocusCompleted(val minutes: Int) : PetEvent
    data object WokeOnTime : PetEvent
    data object Snoozed : PetEvent
    data object Petted : PetEvent
    data object Treat : PetEvent
    data object Played : PetEvent
    data object Tapped : PetEvent
}

data class PetResult(
    val state: PetState,
    val xpGained: Int = 0,
    val coinsGained: Int = 0,
    val leveledUp: Boolean = false,
    val newStage: LifeStage? = null,
    val newBadges: List<Badge> = emptyList(),
    /** Short note for the user, e.g. "Full! Treats reset tomorrow". */
    val note: String? = null,
)

data class MoodContext(
    val now: Instant,
    val zone: ZoneId,
    val ambient: AmbientMode,
    val condition: Condition?,
    val isDaylight: Boolean,
    val focusRunning: Boolean,
    val celebrating: Boolean,
)

object PetEngine {
    const val HAPPINESS_FLOOR = 20f
    const val DECAY_PER_HOUR = 2f
    const val DAILY_PET_XP_CAP = 20
    const val DAILY_FREE_TREATS = 3
    const val DAILY_PLAY_XP = 5

    val STARTER_ITEMS = setOf("basket", "yarn", "cozy_room")
    val STARTER_EQUIPPED = mapOf(Slot.BED to "basket", Slot.TOY to "yarn", Slot.BACKDROP to "cozy_room")

    val SHOP: List<ShopItem> = listOf(
        ShopItem("basket", "Wicker basket", Slot.BED, 0),
        ShopItem("cushion", "Velvet cushion", Slot.BED, 60),
        ShopItem("cloud_bed", "Cloud bed", Slot.BED, 150, 5),
        ShopItem("royal_bed", "Royal bed", Slot.BED, 400, 12),
        ShopItem("yarn", "Ball of yarn", Slot.TOY, 0),
        ShopItem("feather", "Feather wand", Slot.TOY, 40),
        ShopItem("plush_star", "Plush star", Slot.TOY, 80, 3),
        ShopItem("rocket", "Toy rocket", Slot.TOY, 200, 8),
        ShopItem("bandana", "Red bandana", Slot.NECK, 50),
        ShopItem("bow", "Pink bow", Slot.NECK, 50),
        ShopItem("bell_collar", "Bell collar", Slot.NECK, 90, 2),
        ShopItem("scarf", "Knitted scarf", Slot.NECK, 120, 4),
        ShopItem("party_hat", "Party hat", Slot.HEAD, 80, 2),
        ShopItem("beanie", "Cosy beanie", Slot.HEAD, 120, 4),
        ShopItem("flower_crown", "Flower crown", Slot.HEAD, 160, 6),
        ShopItem("crown", "Tiny crown", Slot.HEAD, 500, 15),
        ShopItem("round_glasses", "Round glasses", Slot.FACE, 100, 3),
        ShopItem("sunglasses", "Sunglasses", Slot.FACE, 140, 5),
        ShopItem("monocle", "Monocle", Slot.FACE, 220, 10),
        ShopItem("cozy_room", "Cosy room", Slot.BACKDROP, 0),
        ShopItem("sunny_loft", "Sunny loft", Slot.BACKDROP, 120, 2),
        ShopItem("forest_cabin", "Forest cabin", Slot.BACKDROP, 250, 6),
        ShopItem("night_city", "City apartment", Slot.BACKDROP, 300, 9),
        ShopItem("space_station", "Space station", Slot.BACKDROP, 600, 16),
    )

    fun item(id: String): ShopItem? = SHOP.firstOrNull { it.id == id }

    val BADGES: List<Badge> = listOf(
        Badge("first_focus", "First focus", "Finish your first focus session"),
        Badge("focus_10", "Deep worker", "Finish 10 focus sessions"),
        Badge("focus_50", "Flow master", "Finish 50 focus sessions"),
        Badge("early_bird", "Early bird", "Get up at the first alarm 5 times"),
        Badge("streak_3", "Warming up", "Spend time together 3 days in a row"),
        Badge("streak_7", "One week strong", "A 7-day streak"),
        Badge("streak_30", "Inseparable", "A 30-day streak"),
        Badge("best_friends", "Best friends", "Give 100 pets"),
        Badge("snack_time", "Snack time", "Share 25 treats"),
        Badge("level_5", "Growing up", "Reach level 5"),
        Badge("level_12", "All grown up", "Reach level 12"),
        Badge("collector", "Collector", "Own 10 items"),
    )

    private fun earned(id: String, s: PetState): Boolean = when (id) {
        "first_focus" -> s.counters.focusSessions >= 1
        "focus_10" -> s.counters.focusSessions >= 10
        "focus_50" -> s.counters.focusSessions >= 50
        "early_bird" -> s.counters.wokeOnTime >= 5
        "streak_3" -> s.bestStreak >= 3
        "streak_7" -> s.bestStreak >= 7
        "streak_30" -> s.bestStreak >= 30
        "best_friends" -> s.counters.pets >= 100
        "snack_time" -> s.counters.treats >= 25
        "level_5" -> level(s.xp) >= 5
        "level_12" -> level(s.xp) >= 12
        "collector" -> s.owned.size >= 10
        else -> false
    }

    // ---------------------------------------------------------- levels

    /** Total XP needed to reach [level]: 0, 50, 150, 300, 500, 750 ... */
    fun xpForLevel(level: Int): Long = 25L * (level - 1) * level

    fun level(xp: Long): Int {
        // Solve 25 L (L-1) <= xp for the largest L.
        var l = floor((1 + sqrt(1 + 4 * xp / 25.0)) / 2).toInt().coerceAtLeast(1)
        while (xpForLevel(l + 1) <= xp) l++
        while (l > 1 && xpForLevel(l) > xp) l--
        return l
    }

    /** 0..1 progress from the current level to the next. */
    fun levelProgress(xp: Long): Float {
        val l = level(xp)
        val lo = xpForLevel(l); val hi = xpForLevel(l + 1)
        return ((xp - lo).toFloat() / (hi - lo)).coerceIn(0f, 1f)
    }

    fun stage(level: Int): LifeStage = when {
        level >= 12 -> LifeStage.GROWN
        level >= 5 -> LifeStage.YOUNG
        else -> LifeStage.BABY
    }

    // ---------------------------------------------------------- lifecycle

    fun adopt(species: Species, name: String, now: Instant): PetState =
        PetState(adopted = true, species = species, name = name.trim().ifBlank { species.label }, adoptedAt = now.toEpochMilli(),
            lastInteractionAt = now.toEpochMilli(), lastDecayAt = now.toEpochMilli(), coins = 30)

    /**
     * Swaps the pet for a new one. The new pet starts as a baby at level 1; everything the
     * person earned stays: coins, items (and what is worn), badges, streaks and lifetime counts.
     */
    fun changePet(s: PetState, species: Species, name: String, now: Instant): PetState =
        s.copy(
            adopted = true, species = species, name = name.trim().ifBlank { species.label }, xp = 0,
            happiness = 75f, adoptedAt = now.toEpochMilli(), lastInteractionAt = now.toEpochMilli(), lastDecayAt = now.toEpochMilli(),
        )

    /** Lets happiness drift down while ignored; never below the floor, never "dies". */
    fun decay(s: PetState, now: Instant): PetState {
        val nowMs = now.toEpochMilli()
        if (s.lastDecayAt == 0L) return s.copy(lastDecayAt = nowMs)
        val hours = (nowMs - s.lastDecayAt) / 3_600_000f
        if (hours < 0.25f) return s
        val h = if (s.happiness <= HAPPINESS_FLOOR) s.happiness else (s.happiness - hours * DECAY_PER_HOUR).coerceAtLeast(HAPPINESS_FLOOR)
        return s.copy(happiness = h, lastDecayAt = nowMs)
    }

    /** Free treats still available [today]. A count saved on an earlier day no longer applies. */
    fun treatsLeft(s: PetState, today: LocalDate): Int =
        (DAILY_FREE_TREATS - rollDaily(s, today).dailyTreats).coerceAtLeast(0)

    private fun rollDaily(s: PetState, today: LocalDate): PetState =
        if (s.dailyDate == today.toString()) s else s.copy(dailyDate = today.toString(), dailyPetXp = 0, dailyTreats = 0, dailyPlays = 0)

    /** Streak + first-activity-of-the-day bonus. */
    private fun touchStreak(s: PetState, today: LocalDate): Triple<PetState, Int, Int> {
        val last = s.lastActiveDate?.let(LocalDate::parse)
        if (last == today) return Triple(s, 0, 0)
        val streak = if (last != null && last.plusDays(1) == today) s.streakDays + 1 else 1
        val bonusXp = 20
        val bonusCoins = 5 + 2 * minOf(streak, 7)
        return Triple(
            s.copy(streakDays = streak, bestStreak = maxOf(s.bestStreak, streak), lastActiveDate = today.toString()),
            bonusXp, bonusCoins,
        )
    }

    fun apply(state: PetState, event: PetEvent, now: Instant, zone: ZoneId): PetResult {
        val today = now.atZone(zone).toLocalDate()
        var s = rollDaily(decay(state, now), today)
        var xp = 0
        var coins = 0
        var happy = 0f
        var note: String? = null
        var interaction = true
        val c = s.counters

        when (event) {
            is PetEvent.FocusCompleted -> {
                val m = event.minutes.coerceIn(0, 180)
                xp = 2 * m
                coins = (m / 5) * 2
                happy = 8f
                s = s.copy(counters = c.copy(focusSessions = c.focusSessions + 1, focusMinutes = c.focusMinutes + m))
            }
            PetEvent.WokeOnTime -> {
                xp = 30; coins = 15; happy = 10f
                s = s.copy(counters = c.copy(wokeOnTime = c.wokeOnTime + 1))
            }
            PetEvent.Snoozed -> {
                interaction = false
                s = s.copy(counters = c.copy(snoozes = c.snoozes + 1))
            }
            PetEvent.Petted -> {
                happy = 3f
                if (s.dailyPetXp < DAILY_PET_XP_CAP) { xp = 2; s = s.copy(dailyPetXp = s.dailyPetXp + 2) }
                s = s.copy(counters = c.copy(pets = c.pets + 1))
            }
            PetEvent.Treat -> {
                if (s.dailyTreats >= DAILY_FREE_TREATS) {
                    return PetResult(s, note = "${s.name} is full. More treats tomorrow!")
                }
                xp = 3; happy = 10f
                s = s.copy(dailyTreats = s.dailyTreats + 1, counters = c.copy(treats = c.treats + 1))
            }
            PetEvent.Played -> {
                happy = 6f
                if (s.dailyPlays < DAILY_PLAY_XP) xp = 5
                s = s.copy(dailyPlays = s.dailyPlays + 1, counters = c.copy(plays = c.plays + 1))
            }
            PetEvent.Tapped -> { happy = 1f }
        }

        if (interaction) {
            val (st, bx, bc) = touchStreak(s, today)
            s = st; xp += bx; coins += bc
            if (bx > 0) note = note ?: "Day ${s.streakDays} together! +$bc coins"
            s = s.copy(lastInteractionAt = now.toEpochMilli())
        }

        val beforeLevel = level(state.xp)
        s = s.copy(
            xp = s.xp + xp,
            coins = s.coins + coins,
            happiness = (s.happiness + happy).coerceIn(0f, 100f),
        )
        val afterLevel = level(s.xp)
        val newStage = stage(afterLevel).takeIf { it != stage(beforeLevel) }
        val newBadges = BADGES.filter { it.id !in s.badges && earned(it.id, s) }
        if (newBadges.isNotEmpty()) s = s.copy(badges = s.badges + newBadges.map { it.id })
        return PetResult(s, xp, coins, afterLevel > beforeLevel, newStage, newBadges, note)
    }

    sealed interface ShopResult {
        data class Ok(val state: PetState) : ShopResult
        data class Refused(val reason: String) : ShopResult
    }

    fun buy(s: PetState, itemId: String): ShopResult {
        val item = item(itemId) ?: return ShopResult.Refused("Unknown item")
        if (itemId in s.owned) return ShopResult.Refused("Already yours")
        if (level(s.xp) < item.minLevel) return ShopResult.Refused("Unlocks at level ${item.minLevel}")
        if (s.coins < item.price) return ShopResult.Refused("Need ${item.price - s.coins} more coins")
        var ns = s.copy(coins = s.coins - item.price, owned = s.owned + itemId)
        ns = ns.copy(equipped = ns.equipped + (item.slot to itemId))
        val newBadges = BADGES.filter { it.id !in ns.badges && earned(it.id, ns) }
        if (newBadges.isNotEmpty()) ns = ns.copy(badges = ns.badges + newBadges.map { it.id })
        return ShopResult.Ok(ns)
    }

    fun equip(s: PetState, itemId: String): PetState {
        val item = item(itemId) ?: return s
        if (itemId !in s.owned) return s
        return s.copy(equipped = s.equipped + (item.slot to itemId))
    }

    /** Beds, toys and rooms always keep something equipped; clothes can be taken off. */
    fun unequip(s: PetState, slot: Slot): PetState =
        if (slot == Slot.BED || slot == Slot.TOY || slot == Slot.BACKDROP) s else s.copy(equipped = s.equipped - slot)

    // ---------------------------------------------------------- mood

    fun mood(s: PetState, ctx: MoodContext): Mood {
        val hour = ctx.now.atZone(ctx.zone).hour
        val sinceInteractionMin = (ctx.now.toEpochMilli() - s.lastInteractionAt) / 60_000
        return when {
            ctx.celebrating -> Mood.CELEBRATING
            ctx.ambient == AmbientMode.NIGHT -> Mood.SLEEPING
            sinceInteractionMin in 0..1 -> Mood.HAPPY
            ctx.focusRunning -> Mood.FOCUS_BUDDY
            s.happiness < 35f || sinceInteractionMin > 8 * 60 -> Mood.BORED
            ctx.ambient == AmbientMode.EVENING && (hour >= 21 || hour < 5) -> Mood.SLEEPY
            ctx.condition?.isWet == true -> Mood.RAINY
            ctx.condition == Condition.SNOW -> Mood.SNOWY
            ctx.isDaylight && hour in 11..16 && (ctx.condition == Condition.CLEAR || ctx.condition == Condition.MOSTLY_CLEAR) -> Mood.SUNBATHING
            else -> Mood.CONTENT
        }
    }
}

/** Little speech-bubble lines that tie the pet to what's happening on your desk. */
object PetChatter {
    data class Context(
        val name: String,
        val mood: Mood,
        val hour: Int,
        val rain: RainOutlook?,
        val tempLabel: String?,
        val tempC: Double?,
        val nextEventTitle: String?,
        val minutesUntilNext: Long?,
        val meetingMinutesLeft: Long?,
        val focusToday: Int,
        val streak: Int,
        val minutesToAlarm: Long?,
    )

    fun line(c: Context, seed: Long): String {
        if (c.mood == Mood.SLEEPING) return "Zzz…"
        if (c.mood == Mood.CELEBRATING) return "Woo-hoo! Look at us go!"
        // Urgent first.
        if (c.meetingMinutesLeft != null) return "Shh… meeting. ${c.meetingMinutesLeft} min to go."
        if (c.minutesUntilNext != null && c.minutesUntilNext <= 15 && c.nextEventTitle != null)
            return "“${c.nextEventTitle.take(28)}” starts in ${c.minutesUntilNext} min!"
        val rain = c.rain
        if (rain is RainOutlook.RainSoon && rain.inMinutes <= 60) return "Rain in ${rain.inMinutes} min. Got an umbrella?"
        if (c.mood == Mood.FOCUS_BUDDY) return pick(seed, "I'll be quiet. You've got this.", "Focus mode: on. Snacks: later.", "…")

        val options = ArrayList<String>()
        when (c.mood) {
            Mood.BORED -> options += listOf("Psst… I'm bored. Got a minute?", "Play with me? Pretty please?")
            Mood.SLEEPY -> options += listOf("*yawn* Getting sleepy…", "Bedtime soon?")
            Mood.RAINY -> options += listOf("Listen to that rain…", "Perfect weather for a nap.")
            Mood.SNOWY -> options += listOf("Snow! Can we go out? No? Okay.", "It's so pretty out there.")
            Mood.SUNBATHING -> options += listOf("Sun's out. Best spot in the house.", "So warm… so cosy…")
            else -> {}
        }
        if (c.hour in 5..10) options += "Good morning! Ready for today?"
        if (c.hour in 12..13) options += "Lunch break? Don't skip it!"
        if (c.tempC != null && c.tempC >= 30) options += "Phew, ${c.tempLabel} out. Drink some water!"
        if (c.tempC != null && c.tempC <= 3) options += "Brr, ${c.tempLabel} outside. Cosy day."
        if (c.focusToday == 0 && c.hour in 9..17) options += "Try a 25-minute focus? I'll keep you company."
        if (c.focusToday >= 3) options += "${c.focusToday} focus sessions today. You're on fire!"
        if (c.streak >= 2) options += "Day ${c.streak} together!"
        if (rain is RainOutlook.RainSoon) options += "Rain later today. Just saying."
        if (c.minutesUntilNext != null && c.nextEventTitle != null && c.minutesUntilNext <= 120)
            options += "Next up: ${c.nextEventTitle.take(24)} in ${OpenMeteo.minutes(c.minutesUntilNext.toInt())}."
        if (c.minutesToAlarm != null && c.minutesToAlarm in 1..(9 * 60) && c.hour >= 20) options += "Alarm in ${OpenMeteo.minutes(c.minutesToAlarm.toInt())}. Sleep well soon!"
        options += listOf("Stretch break? Roll those shoulders.", "Have you had water lately?", "Just vibing on your desk.", "Tap me, I don't bite!")
        return options[(seed.mod(options.size.toLong())).toInt()]
    }

    private fun pick(seed: Long, vararg s: String) = s[(seed.mod(s.size.toLong())).toInt()]
}
