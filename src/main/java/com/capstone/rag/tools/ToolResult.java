package com.capstone.rag.tools;

import java.util.LinkedHashMap;
import java.util.Map;

/** What a tool prints as JSON and the exit code the process ends with. */
public record ToolResult(int exitCode, Map<String, Object> body) {

  static final int SUCCESS = 0;
  static final int FAILURE = 1;
  static final int INVALID_INPUT = 2;

  static ToolResult error(int exitCode, String code, String message) {
    Map<String, Object> error = new LinkedHashMap<>();
    error.put("code", code);
    error.put("message", message);
    return new ToolResult(exitCode, Map.of("error", error));
  }
}
