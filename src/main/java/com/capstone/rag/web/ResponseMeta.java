package com.capstone.rag.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/** The {@code meta} object of every response. */
public record ResponseMeta(
    String requestId, @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> notices) {}
