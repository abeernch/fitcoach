package com.abeernch.fitcoach.data

import androidx.room.withTransaction
import com.abeernch.fitcoach.gym.EXERCISE_BY_ID
import com.abeernch.fitcoach.gym.Pattern
import com.abeernch.fitcoach.gym.ProgrammeBuilder
import com.abeernch.fitcoach.gym.ProgrammeInputs
import com.abeernch.fitcoach.gym.SetResult
import com.abeernch.fitcoach.gym.stressesFrom
import kotlinx.coroutines.flow.Flow

/** Programmes, gym sessions and logged sets. */
class GymRepo(private val db: AppDatabase) {
    private val dao get() = db.gym()

    val activeProgramme: Flow<Programme?> = dao.observeActive()
    val openSession: Flow<GymSession?> = dao.observeOpenSession()
    fun slots(pid: Long): Flow<List<ProgrammeSlot>> = dao.observeSlots(pid)
    fun sessionSets(sid: Long): Flow<List<SetLog>> = dao.observeSets(sid)
    fun recentSessions(n: Int): Flow<List<GymSession>> = dao.observeRecentSessions(n)
    fun sessions(from: Long, to: Long): Flow<List<GymSession>> = dao.observeSessions(from, to)
    fun setsBetween(from: Long, to: Long): Flow<List<SetLog>> = dao.observeSetsBetween(from, to)

    fun inputsFor(p: Profile, prefs: Map<String, Int>) = ProgrammeInputs(
        gymDays = (0..6).filter { p.gymDays and (1 shl it) != 0 },
        minutes = p.gymMinutes,
        experience = p.experience,
        equipment = p.equipment.splitList().toSet(),
        avoid = stressesFrom(p.injuries + " " + p.limitations),
        preference = prefs,
    )

    /** Gym-relevant profile answers, as one string. */
    fun signature(p: Profile): String {
        val i = inputsFor(p, emptyMap())
        return listOf(i.gymDays.joinToString(","), i.minutes, i.experience, i.equipment.sorted().joinToString(","), i.avoid.sorted().joinToString(",")).joinToString("|")
    }

    /** Builds and saves a new programme, retiring the old one. History is kept. */
    suspend fun rebuild(p: Profile, reason: String): Long {
        val prefs = dao.prefs().associate { it.exerciseId to it.score }
        val r = ProgrammeBuilder.build(inputsFor(p, prefs))
        return db.withTransaction {
            dao.deactivateAll()
            val id = dao.insertProgramme(
                Programme(createdAt = System.currentTimeMillis(), startDay = today(), split = r.split, notes = r.notes.joinToString("\n"), reason = reason, active = true, signature = signature(p))
            )
            dao.insertSlots(r.days.flatMapIndexed { di, d ->
                d.slots.mapIndexed { pos, s ->
                    ProgrammeSlot(
                        programmeId = id, dayIndex = di, weekday = d.weekday, dayName = d.name, position = pos, pattern = s.pattern.name,
                        exerciseId = s.exerciseId, sets = s.sets, repMin = s.repMin, repMax = s.repMax, restSec = s.restSec, note = s.note,
                    )
                }
            })
            id
        }
    }

    /** Makes sure there is a programme, rebuilt when the gym days, time, equipment, experience or injuries changed. */
    suspend fun ensure(p: Profile) {
        val a = dao.active()
        when {
            a == null && p.gymDays != 0 -> rebuild(p, "First programme from your profile")
            a != null && a.signature != signature(p) -> rebuild(p, "Rebuilt after your profile changed")
        }
    }

    suspend fun startSession(pid: Long, dayIndex: Int, title: String): Long =
        dao.insertSession(GymSession(day = today(), programmeId = pid, dayIndex = dayIndex, title = title, start = System.currentTimeMillis()))

    suspend fun logSet(sid: Long, exerciseId: String, position: Int, setIndex: Int, kg: Double, reps: Int, from: String?) =
        dao.insertSet(SetLog(sessionId = sid, exerciseId = exerciseId, position = position, setIndex = setIndex, weightKg = kg, reps = reps, at = System.currentTimeMillis(), substitutedFrom = from))

    suspend fun updateSet(s: SetLog) = dao.updateSet(s)
    suspend fun deleteSet(s: SetLog) = dao.deleteSet(s)

    suspend fun finish(sid: Long, rpe: Int?, notes: String) {
        val s = dao.session(sid) ?: return
        if (dao.sets(sid).isEmpty()) { dao.deleteSession(sid); return }
        dao.updateSession(s.copy(end = System.currentTimeMillis(), rpe = rpe, notes = notes))
    }

    suspend fun discard(sid: Long) {
        db.withTransaction { dao.sets(sid).forEach { dao.deleteSet(it) }; dao.deleteSession(sid) }
    }

    /** Past sessions of one exercise, newest first, each as its list of sets. */
    suspend fun history(exerciseId: String): List<List<SetLog>> =
        dao.history(exerciseId).groupBy { it.sessionId }.values.toList()

    /** The last two sessions' sets of an exercise, for the progression rule. */
    suspend fun lastTwo(exerciseId: String): Pair<List<SetResult>, List<SetResult>?> {
        val h = history(exerciseId)
        fun conv(l: List<SetLog>) = l.map { SetResult(it.weightKg, it.reps) }
        return (h.getOrNull(0)?.let(::conv) ?: emptyList()) to h.getOrNull(1)?.let(::conv)
    }

    /**
     * Swaps the exercise in a slot. [always] changes the programme; otherwise only today's session.
     * Either way the choice is remembered, so future programmes lean towards what the person picks.
     */
    suspend fun swap(slot: ProgrammeSlot, newId: String, always: Boolean) {
        val prefs = dao.prefs().associate { it.exerciseId to it.score }
        val step = if (always) 2 else 1
        dao.savePref(ExercisePref(newId, (prefs[newId] ?: 0) + step))
        dao.savePref(ExercisePref(slot.exerciseId, (prefs[slot.exerciseId] ?: 0) - step))
        if (always) {
            val ex = EXERCISE_BY_ID[newId]
            dao.updateSlot(slot.copy(exerciseId = newId, note = if (ex != null && ex.pattern != Pattern.valueOf(slot.pattern)) "Different movement than planned" else "Your choice"))
        }
    }
}
