package com.capstone.rag.support;

import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Replaces Gemini with scripted replies and records the prompts it was given. */
public class StubChatModel implements ChatModel {

  private final List<Prompt> prompts = new ArrayList<>();
  private String reply = "Stub answer. [Sources: 1]";
  private RuntimeException failure;

  @Override
  public ChatResponse call(Prompt prompt) {
    prompts.add(prompt);
    if (failure != null) {
      throw failure;
    }
    return new ChatResponse(List.of(new Generation(new AssistantMessage(reply))));
  }

  public void reply(String text) {
    this.reply = text;
  }

  public void fail(RuntimeException toThrow) {
    this.failure = toThrow;
  }

  public List<Prompt> prompts() {
    return prompts;
  }

  public void reset() {
    prompts.clear();
    reply = "Stub answer. [Sources: 1]";
    failure = null;
  }

  @TestConfiguration(proxyBeanMethods = false)
  public static class Config {

    @Bean
    @Primary
    StubChatModel stubChatModel() {
      return new StubChatModel();
    }
  }
}
