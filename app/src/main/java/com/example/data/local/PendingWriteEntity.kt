package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Local offline write queue entry persisted in Room so every clinical mutation
 * carries an observable idempotency_key, survives process restarts offline,
 * and can be audited or retried idempotently against Firestore.
 */
@Entity(tableName = "pending_writes")
data class PendingWriteEntity(
    @PrimaryKey val idempotencyKey: String,
    val collectionName: String,
    val documentId: String,
    val operationType: String,
    val summaryLabel: String,
    val status: String, // QUEUED, SYNCED, FAILED
    val createdAtWib: String,
    val createdAtEpochMs: Long,
    val lastError: String? = null
)
