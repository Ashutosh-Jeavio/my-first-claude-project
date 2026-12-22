package com.capstone.rag.config;

import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/** Screening settings, bound from {@code rag.screening.*}. */
@ConfigurationProperties("rag.screening")
@Validated
public record ScreeningProperties(
    @DefaultValue("IN") @Pattern(regexp = "^[A-Z]{2}$") String phoneDefaultRegion) {}
