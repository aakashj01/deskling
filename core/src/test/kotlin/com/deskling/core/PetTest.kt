package com.deskling.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class PetTest {
    private val zone = ZoneId.of("UTC")
    private val t0 = Instant.parse("2026-12-12T09:00:00Z")
    private fun fresh() = PetEngine.adopt(Species.FOX, "Biscuit", t0)

    @Test fun levelCurve() {
        assertEquals(1, PetEngine.level(0))
        assertEquals(1, PetEngine.level(49))
        assertEquals(2, PetEngine.level(50))
        assertEquals(3, PetEngine.level(150))
        assertEquals(5, PetEngine.level(500))
        assertEquals(12, PetEngine.level(PetEngine.xpForLevel(12)))
        assertEquals(11, PetEngine.level(PetEngine.xpForLevel(12) - 1))
        assertEquals(0.5f, PetEngine.levelProgress(100), 0.001f)
        assertEquals(LifeStage.BABY, PetEngine.stage(4))
        assertEquals(LifeStage.YOUNG, PetEngine.stage(5))
        assertEquals(LifeStage.GROWN, PetEngine.stage(12))
    }

    @Test fun focusSessionAwardsXpCoinsAndBadgeWithDailyBonus() {
        val r = PetEngine.apply(fresh(), PetEvent.FocusCompleted(25), t0, zone)
        // 50 for focus + 20 first-activity-of-day bonus
        assertEquals(70, r.xpGained)
        assertEquals(10 + 7, r.coinsGained)
        assertTrue(r.leveledUp)
        assertEquals(listOf("first_focus"), r.newBadges.map { it.id })
        assertEquals(1, r.state.streakDays)
        // A second session the same day gets no daily bonus.
        val r2 = PetEngine.apply(r.state, PetEvent.FocusCompleted(25), t0.plusSeconds(3600), zone)
        assertEquals(50, r2.xpGained)
    }

    @Test fun streakGrowsDailyAndResetsAfterGap() {
        var s = fresh()
        for (d in 0L..6L) s = PetEngine.apply(s, PetEvent.Petted, t0.plus(Duration.ofDays(d)), zone).state
        assertEquals(7, s.streakDays)
        assertTrue("streak_7" in s.badges)
        s = PetEngine.apply(s, PetEvent.Petted, t0.plus(Duration.ofDays(9)), zone).state
        assertEquals(1, s.streakDays)
        assertEquals(7, s.bestStreak)
    }

    @Test fun dailyCapsOnPettingAndTreats() {
        var s = fresh()
        var xp = 0
        repeat(30) { xp += PetEngine.apply(s, PetEvent.Petted, t0, zone).also { s = it.state }.xpGained }
        assertEquals(20 + 20, xp) // 20 daily bonus + 20 petting cap
        repeat(3) { s = PetEngine.apply(s, PetEvent.Treat, t0, zone).state }
        val full = PetEngine.apply(s, PetEvent.Treat, t0, zone)
        assertNotNull(full.note)
        assertEquals(3, full.state.counters.treats)
        // Next day treats are back.
        val tomorrow = PetEngine.apply(full.state, PetEvent.Treat, t0.plus(Duration.ofDays(1)), zone)
        assertEquals(4, tomorrow.state.counters.treats)
    }

    @Test fun treatsLeftResetsAtMidnightWithoutAnyAction() {
        var s = fresh()
        val today = t0.atZone(zone).toLocalDate()
        assertEquals(3, PetEngine.treatsLeft(s, today))
        repeat(3) { s = PetEngine.apply(s, PetEvent.Treat, t0, zone).state }
        assertEquals(0, PetEngine.treatsLeft(s, today))
        // The saved count is still yesterday's, but the next day shows all three again.
        assertEquals(3, s.dailyTreats)
        assertEquals(3, PetEngine.treatsLeft(s, today.plusDays(1)))
    }

    @Test fun happinessNeverDropsBelowFloor() {
        val s = fresh().copy(happiness = 60f)
        val later = PetEngine.decay(s, t0.plus(Duration.ofDays(30)))
        assertEquals(PetEngine.HAPPINESS_FLOOR, later.happiness, 0.001f)
        val r = PetEngine.apply(later, PetEvent.Snoozed, t0.plus(Duration.ofDays(30)), zone)
        assertEquals(PetEngine.HAPPINESS_FLOOR, r.state.happiness, 0.001f)
        assertEquals(1, r.state.counters.snoozes)
    }

    @Test fun shopRules() {
        var s = fresh().copy(coins = 100)
        assertTrue(PetEngine.buy(s, "cloud_bed") is PetEngine.ShopResult.Refused) // level 5
        assertTrue(PetEngine.buy(s, "basket") is PetEngine.ShopResult.Refused) // owned
        val ok = PetEngine.buy(s, "bandana") as PetEngine.ShopResult.Ok
        s = ok.state
        assertEquals(50, s.coins)
        assertEquals("bandana", s.equipped[Slot.NECK])
        assertTrue(PetEngine.buy(s, "scarf") is PetEngine.ShopResult.Refused)
        s = PetEngine.unequip(s, Slot.NECK)
        assertFalse(Slot.NECK in s.equipped)
        assertEquals("basket", PetEngine.unequip(s, Slot.BED).equipped[Slot.BED])
    }

    @Test fun moodPriorities() {
        val s = fresh().copy(lastInteractionAt = t0.minus(Duration.ofHours(2)).toEpochMilli(), happiness = 80f)
        fun ctx(ambient: AmbientMode = AmbientMode.DAY, cond: Condition? = Condition.CLOUDY, focus: Boolean = false, at: Instant = t0, cel: Boolean = false) =
            MoodContext(at, zone, ambient, cond, true, focus, cel)
        assertEquals(Mood.SLEEPING, PetEngine.mood(s, ctx(AmbientMode.NIGHT)))
        assertEquals(Mood.CELEBRATING, PetEngine.mood(s, ctx(AmbientMode.NIGHT, cel = true)))
        assertEquals(Mood.FOCUS_BUDDY, PetEngine.mood(s, ctx(focus = true)))
        assertEquals(Mood.RAINY, PetEngine.mood(s, ctx(cond = Condition.RAIN)))
        assertEquals(Mood.SUNBATHING, PetEngine.mood(s, ctx(cond = Condition.CLEAR, at = Instant.parse("2026-12-12T13:00:00Z"))))
        assertEquals(Mood.CONTENT, PetEngine.mood(s, ctx()))
        assertEquals(Mood.BORED, PetEngine.mood(s.copy(happiness = 25f), ctx()))
        assertEquals(Mood.HAPPY, PetEngine.mood(s.copy(lastInteractionAt = t0.toEpochMilli()), ctx()))
    }

    @Test fun chatterPrefersUrgentThings() {
        val base = PetChatter.Context("Biscuit", Mood.CONTENT, 10, null, "7°", 7.0, "Design review", 10, null, 0, 1, null)
        assertTrue(PetChatter.line(base, 3).contains("Design review"))
        assertTrue(PetChatter.line(base.copy(meetingMinutesLeft = 12), 3).contains("12 min to go"))
        assertTrue(PetChatter.line(base.copy(minutesUntilNext = null, rain = RainOutlook.RainSoon(20, null)), 3).contains("Rain in 20"))
        assertEquals("Zzz…", PetChatter.line(base.copy(mood = Mood.SLEEPING), 3))
        for (seed in 0L..50L) assertTrue(PetChatter.line(base.copy(minutesUntilNext = null, nextEventTitle = null), seed).isNotBlank())
    }

    @Test fun changingPetKeepsWhatYouEarned() {
        val old = PetEngine.adopt(Species.FOX, "Biscuit", t0).copy(
            xp = 900, coins = 145, streakDays = 6, bestStreak = 9, badges = setOf("first_focus"),
            owned = PetEngine.STARTER_ITEMS + "party_hat", equipped = PetEngine.STARTER_EQUIPPED + (Slot.HEAD to "party_hat"),
            counters = PetCounters(focusSessions = 14),
        )
        val later = t0.plus(Duration.ofDays(30))
        val new = PetEngine.changePet(old, Species.BUNNY, "  Clover ", later)
        assertEquals(Species.BUNNY, new.species)
        assertEquals("Clover", new.name)
        assertEquals(0L, new.xp)
        assertEquals(LifeStage.BABY, PetEngine.stage(PetEngine.level(new.xp)))
        assertEquals(145, new.coins)
        assertEquals(old.owned, new.owned)
        assertEquals(old.equipped, new.equipped)
        assertEquals(old.badges, new.badges)
        assertEquals(6, new.streakDays)
        assertEquals(14, new.counters.focusSessions)
        assertEquals(later.toEpochMilli(), new.adoptedAt)
        assertEquals("Raccoon", PetEngine.changePet(old, Species.RACCOON, " ", later).name)
    }
}
