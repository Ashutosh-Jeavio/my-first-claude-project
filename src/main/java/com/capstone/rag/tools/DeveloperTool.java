package com.capstone.rag.tools;

import org.springframework.boot.ApplicationArguments;

/** A read-only developer tool that {@link ToolsRunner} can run by name. */
public interface DeveloperTool {

  String name();

  ToolResult run(ApplicationArguments arguments);
}
