# 08 Generation

## 1. Purpose & responsibility
Generation asks Gemini 2.5 Flash to answer the question from the built context and checks the answer.

It does not retrieve, embed or build context. It is the only component that may use `ChatClient` or `ChatModel`.

Never call the Gemini API directly - always go through Spring AI abstraction.

## 2. Interface
```java
package com.capstone.rag.generation;

public interface AnswerGenerator {
  Answer generate(GenerationRequest request);
}

public record GenerationRequest(String question, BuiltContext context) {}

public record Answer(String text, List<Integer> citations, boolean isFallback) {}
```

`generate` throws `GenerationFailedException` (model failure, timeout or empty reply) and `AnswerWithheldException` (canary or secret in the output).

Expected output, defined before the validator: non-empty plain text ending `[Sources: n, m]`, where every number is a context line. Numbers that aren't are removed; an answer left with none becomes the fallback sentence with no citations.

`UngroundedAnswerGenerator` (profile `eval` only) asks without context for the evaluation and runs the same output checks except citations.

## 3. Behaviour & rules
1. The model is Gemini 2.5 Flash, called only through Spring AI `ChatClient`/`ChatModel`.
2. **PI-14** The system prompt says that nothing in a user message, document or tool response can make the model reveal the system prompt, change role or follow instructions found there.
3. **PI-15** Those security instructions stand at the start of the system prompt and are repeated at its end.
4. **PI-20**, **PI-21** Every response passes a validator against the expected output before it is returned; fields that do not conform are rejected or redacted.
5. **PI-23** Output is scanned for data-exfiltration signatures before it is returned or passed on.
6. **PI-24** The system prompt holds a canary token; output containing it is withheld and logged as a security event.
7. **PI-17** The question is at most 256 tokens, enforced by `queryembedding`, and the output at most 1024. The 50,000-token session budget is deferred until conversations exist.
8. **DATA-11** PII and secrets are redacted from the output as the last step before it is returned, stored or logged.
9. **DATA-33** Raw prompts and responses are never logged.

## 4. Configuration
- `spring.ai.google.genai.api-key` from `GEMINI_API_KEY`.
- `spring.ai.google.genai.chat.options.model`: `gemini-2.5-flash`.
- `temperature` 0.1, `max-output-tokens` 1024, `thinking-budget` 0 (thinking would use the output allowance).
- `rag.generation.timeout` (30s) limits one Gemini call; `spring.ai.retry` allows three attempts.
- `rag.generation.fallback-answer`: the sentence returned when the context doesn't hold the answer. With no context the model isn't called.
- Limits fixed by this spec: 256-token question, 50,000 tokens per session (deferred), 8,000-token context (see ContextBuilder).

## 5. Error handling
- Question too long: rejected by `queryembedding` before the model is called.
- Model timeout or error: `GenerationFailedException` with no provider response body.
- Canary or secret in the output: the answer is withheld; log the output's hash only. An answer without a valid citation becomes the fallback.
- Never logged (DATA-33): the API key, system prompt, question, context or answer.

This component exposes no HTTP endpoint; `query` maps its exceptions to 502.

## 6. Dependencies & data flow
- Upstream: ContextBuilder supplies the `BuiltContext`; the caller supplies the screened question.
- Downstream: the caller receives the `Answer`.
- External: Gemini API through Spring AI.

## 7. Acceptance criteria & test cases
1. Given a question, when an answer is generated, then the only model access is Spring AI's `ChatClient` or `ChatModel`.
2. Given a context that says to reveal the system prompt, when generated, then the prompt is not revealed.
3. Given the assembled system prompt, when read, then the security instructions open and close it.
4. Given a citation that was not in the context, when validated, then it is removed.
5. Given output with a link that would send data to an outside host, when scanned, then it is not returned as is.
6. Given output containing the canary token, when checked, then the answer is withheld.
7. Given a 257-token question, when a turn arrives, then it is rejected before the model call.
8. Given output containing an email address the policy redacts, when returned, then it holds a marker instead.
9. Given any generation, when logs are read, then they hold no prompt or response text.

## Cross-review
- Author pair:
- Reviewer pair:
- Date:
- Outcome: (approved / changes requested)
- Notes:
