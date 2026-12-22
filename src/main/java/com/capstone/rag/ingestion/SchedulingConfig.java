package com.capstone.rag.ingestion;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns scheduling on for the application, but not for a one-shot tool run. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@Profile("!tools")
class SchedulingConfig {}
