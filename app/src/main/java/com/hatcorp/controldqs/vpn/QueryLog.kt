package com.hatcorp.controldqs.vpn

import com.hatcorp.controldqs.net.DnsMessages
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

/** One DNS lookup the TV made through the VPN. */
data class QueryRecord(
    val timeMillis: Long,
    val name: String,
    val type: Int,
    val outcome: DnsMessages.Outcome,
)

/**
 * Recent DNS activity, so you can see on the TV what Control D is blocking.
 *
 * Memory only, never written to disk, and cleared every time the VPN connects.
 */
object QueryLog {
    const val CAPACITY = 300

    private val lock = Any()
    private val buffer = ArrayDeque<QueryRecord>(CAPACITY)
    private val _records = MutableStateFlow<List<QueryRecord>>(emptyList())

    /** Newest first. */
    val records: StateFlow<List<QueryRecord>> = _records.asStateFlow()

    val blocked = AtomicLong(0)
    val total = AtomicLong(0)

    fun add(record: QueryRecord) {
        total.incrementAndGet()
        if (record.outcome == DnsMessages.Outcome.Blocked) blocked.incrementAndGet()
        synchronized(lock) {
            if (buffer.size == CAPACITY) buffer.removeLast()
            buffer.addFirst(record)
            _records.value = buffer.toList()
        }
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _records.value = emptyList()
        }
        blocked.set(0)
        total.set(0)
    }
}
