package com.blodyblood.app.data.repository

import android.content.Context
import com.blodyblood.app.widget.WidgetRefresh
import com.blodyblood.app.data.local.GlucoseRecordDao
import com.blodyblood.app.data.local.ReminderDao
import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.model.Reminder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class GlucoseRepositoryImpl @Inject constructor(
    private val dao: GlucoseRecordDao,
    @ApplicationContext private val context: Context,
) : GlucoseRepository {
    override fun observeAll(): Flow<List<GlucoseRecord>> = dao.observeAll()
    override fun observeByMember(memberId: Long): Flow<List<GlucoseRecord>> = dao.observeByMember(memberId)
    override fun observeCountsByMember(): Flow<Map<Long, Int>> =
        dao.observeCountsByMember().map { rows -> rows.associate { it.memberId to it.count } }
    override fun observeInRange(startMillis: Long, endMillis: Long): Flow<List<GlucoseRecord>> =
        dao.observeInRange(startMillis, endMillis)
    override suspend fun getSnapshotByMember(memberId: Long): List<GlucoseRecord> =
        dao.getSnapshotByMember(memberId)
    override suspend fun getById(id: Long): GlucoseRecord? = dao.getById(id)
    override suspend fun getLatest(): GlucoseRecord? = dao.getLatest()
    override suspend fun countInRange(startMillis: Long, endMillis: Long): Int =
        dao.countInRange(startMillis, endMillis)
    override suspend fun countByMember(memberId: Long): Int = dao.countByMember(memberId)
    override suspend fun add(record: GlucoseRecord): Long = dao.insert(record).also { WidgetRefresh.request(context) }
    override suspend fun update(record: GlucoseRecord) {
        dao.update(record)
        WidgetRefresh.request(context)
    }
    override suspend fun delete(record: GlucoseRecord) {
        dao.delete(record)
        WidgetRefresh.request(context)
    }
    override suspend fun deleteById(id: Long) {
        dao.deleteById(id)
        WidgetRefresh.request(context)
    }
}

class ReminderRepositoryImpl @Inject constructor(
    private val dao: ReminderDao,
) : ReminderRepository {
    override fun observeAll(): Flow<List<Reminder>> = dao.observeAll()
    override fun observeByMember(memberId: Long): Flow<List<Reminder>> = dao.observeByMember(memberId)
    override fun observeScheduledCountsByMember(): Flow<Map<Long, Int>> =
        dao.observeScheduledCountsByMember().map { rows -> rows.associate { it.memberId to it.count } }
    override suspend fun getEnabled(): List<Reminder> = dao.getEnabled()
    override suspend fun getById(id: Long): Reminder? = dao.getById(id)
    override suspend fun countScheduledByMember(memberId: Long): Int = dao.countScheduledByMember(memberId)
    override suspend fun add(reminder: Reminder): Long = dao.insert(reminder)
    override suspend fun update(reminder: Reminder) = dao.update(reminder)
    override suspend fun delete(reminder: Reminder) = dao.delete(reminder)
    override suspend fun deleteById(id: Long) = dao.deleteById(id)
}
