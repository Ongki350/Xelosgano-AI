package com.example.ai

import kotlinx.coroutines.sync.Mutex

object ModelHandleHolder {
    @Volatile
    var handle: Long = 0L

    @Volatile
    var embeddingHandle: Long = 0L

    @Volatile
    var visionHandle: Long = 0L

    @Volatile
    var modelBHandle: Long = 0L

    val inferenceMutex = Mutex()
}
