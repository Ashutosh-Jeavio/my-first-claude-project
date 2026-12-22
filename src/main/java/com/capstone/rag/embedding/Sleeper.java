package com.capstone.rag.embedding;

import java.time.Duration;

/** Waits between retries; tests replace it so they never sleep. */
interface Sleeper {

  void sleep(Duration delay) throws InterruptedException;
}
