package dev.drift.util

import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** One daemon thread that runs jobs in order. After shutdown, late jobs are dropped instead of throwing. */
fun backgroundWorker(name: String): ThreadPoolExecutor = ThreadPoolExecutor(
    1, 1, 0L, TimeUnit.MILLISECONDS, LinkedBlockingQueue(),
    { r -> Thread(r, name).apply { isDaemon = true } },
    ThreadPoolExecutor.DiscardPolicy(),
)
