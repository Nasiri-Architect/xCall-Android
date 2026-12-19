// app/src/main/java/com/example/core/data/repository/CallHistoryRepository.kt
package com.example.core.data.repository

import com.example.core.data.db.CallLogDao
import com.example.core.data.db.CallLogEntity
import com.example.core.data.db.OutboxDao
import com.example.core.data.db.PendingEventAckEntity
import com.example.core.model.TurnCredentialsResponse
import com.example.core.network.ApiResult
import com.example.core.network.RelayApiService
import com.example.core.network.safeApiCall
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CallHistoryRepository @Inject constructor(
    private val callLogDao: CallLogDao,
    private val outboxDao: OutboxDao,
    private val apiService: RelayApiService,
    private val moshi: Moshi,
) {
    fun observeAllCalls(): Flow<List<CallLogEntity>> = callLogDao.observeAll()
    fun observeMissedCalls(): Flow<List<CallLogEntity>> = callLogDao.observeMissedCalls()
    fun observeUnreadMissedCount(): Flow<Int> = callLogDao.observeUnreadMissedCount()

    suspend fun fetchFreshTurnCredentials(): ApiResult<TurnCredentialsResponse> =
        withContext(Dispatchers.IO) {
            safeApiCall(moshi) { apiService.getTurnCredentials() }
        }

    suspend fun recordOutgoingCall(callId: String, peerCode: String, outcome: String, durationSeconds: Long = 0L) {
        callLogDao.upsert(
            CallLogEntity(
                callId = callId,
                peerCode = peerCode,
                direction = CallLogEntity.DIR_OUTGOING,
                outcome = outcome,
                durationSeconds = durationSeconds,
                timestamp = System.currentTimeMillis(),
                isRead = true,
            ),
        )
    }

    suspend fun recordIncomingCall(
        callId: String,
        peerCode: String,
        outcome: String,
        durationSeconds: Long = 0L,
        eventId: String? = null,
        timestamp: Long = System.currentTimeMillis(),
        isRead: Boolean = outcome == CallLogEntity.OUTCOME_ANSWERED,
    ) {
        callLogDao.upsert(
            CallLogEntity(
                callId = callId,
                eventId = eventId,
                peerCode = peerCode,
                direction = CallLogEntity.DIR_INCOMING,
                outcome = outcome,
                durationSeconds = durationSeconds,
                timestamp = timestamp,
                isRead = isRead,
            ),
        )
    }

    suspend fun updateOutcome(callId: String, outcome: String, durationSeconds: Long = 0L) {
        callLogDao.updateOutcome(callId, outcome, durationSeconds)
    }

    /**
     * Persists a server-pushed missed_call event locally and enqueues event_ack
     * so the server deletes it after reliable local storage.
     */
    suspend fun persistMissedCallAndQueueAck(
        eventId: String,
        callId: String,
        fromCode: String,
        reason: String,
        ts: Long,
    ) {
        val outcome = when (reason) {
            "offline" -> CallLogEntity.OUTCOME_MISSED_OFFLINE
            else -> CallLogEntity.OUTCOME_MISSED_NO_ANSWER
        }
        recordIncomingCall(
            callId = callId,
            peerCode = fromCode,
            outcome = outcome,
            eventId = eventId,
            timestamp = if (ts > 0L) ts else System.currentTimeMillis(),
            isRead = false,
        )
        outboxDao.enqueueAck(
            PendingEventAckEntity(
                ackId = eventId,
                ackType = PendingEventAckEntity.TYPE_EVENT_ACK,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun markAllRead() {
        callLogDao.markAllRead()
    }

    suspend fun deleteCallLog(id: Long) {
        callLogDao.deleteById(id)
    }
}
