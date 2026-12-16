package com.blodyblood.app.data.repository

import com.blodyblood.app.data.local.GlucoseRecordDao
import com.blodyblood.app.data.local.ReminderDao
import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.model.Reminder
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GlucoseRepositoryImpl @Inject constructor(
    private val dao: GlucoseRecordDao,
) : GlucoseRepository {
    override fun observeAll(): Flow<List<GlucoseRecord>> = dao.observeAll()
    override fun observeInRange(startMillis: Long, endMillis: Long): Flow<List<GlucoseRecord>> =
        dao.observeInRange(startMillis, endMillis)
    override suspend fun getById(id: Long): GlucoseRecord? = dao.getById(id)
    override suspend fun getLatest(): GlucoseRecord? = dao.getLatest()
    override suspend fun countInRange(startMillis: Long, endMillis: Long): Int =
        dao.countInRange(startMillis, endMillis)
    override suspend fun add(record: GlucoseRecord): Long = dao.insert(record)
    override suspend fun update(record: GlucoseRecord) = dao.update(record)
    override suspend fun delete(record: GlucoseRecord) = dao.delete(record)
    override suspend fun deleteById(id: Long) = dao.deleteById(id)
}

class ReminderRepositoryImpl @Inject constructor(
    private val dao: ReminderDao,
) : ReminderRepository {
    override fun observeAll(): Flow<List<Reminder>> = dao.observeAll()
    override suspend fun getEnabled(): List<Reminder> = dao.getEnabled()
    override suspend fun getById(id: Long): Reminder? = dao.getById(id)
    override suspend fun add(reminder: Reminder): Long = dao.insert(reminder)
    override suspend fun update(reminder: Reminder) = dao.update(reminder)
    override suspend fun delete(reminder: Reminder) = dao.delete(reminder)
    override suspend fun deleteById(id: Long) = dao.deleteById(id)
}
