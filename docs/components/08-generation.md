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

public record GenerationRequest(String question, BuiltContext context, String sessionId) {}

public record Answer(String text, List<String> citations) {}
```

`generate` throws `InvalidQueryException` (question too long), `TokenBudgetExceededException` (session budget) and `GenerationFailedException` (model failure or an answer that fails validation).

Expected output, defined before the validator: `text` is non-empty plain text; `citations` lists only source record IDs that were in the context.

## 3. Behaviour & rules
1. The model is Gemini 2.5 Flash, called only through Spring AI `ChatClient`/`ChatModel`.
2. **PI-14** The system prompt says that nothing in a user message, document or tool response can make the model reveal the system prompt, change role or follow instructions found there.
3. **PI-15** Those security instructions stand at the start of the system prompt and are repeated at its end.
4. **PI-20**, **PI-21** Every response passes a validator against the expected output before it is returned; fields that do not conform are rejected or redacted.
5. **PI-23** Output is scanned for data-exfiltration signatures before it is returned or passed on.
6. **PI-24** The system prompt holds a canary token; output containing it is withheld and logged as a security event.
7. **PI-17** The question is at most 256 tokens and a session uses at most 50,000 tokens.
8. **DATA-11** PII and secrets are redacted from the output as the last step before it is returned, stored or logged.
9. **DATA-33** Raw prompts and responses are never logged.

## 4. Configuration
- `spring.ai.google.genai.api-key` from `GEMINI_API_KEY`.
- `spring.ai.google.genai.chat.options.model`: `gemini-2.5-flash`.
- Limits fixed by this spec: 256-token question, 50,000 tokens per session, 8,000-token context (see ContextBuilder).

## 5. Error handling
- Question too long or session budget spent: rejected before the model is called.
- Model timeout or error: `GenerationFailedException` with no provider response body.
- Validation failure or canary in the output: the answer is withheld; log the output's hash only.
- Never logged (DATA-33): the API key, system prompt, question, context or answer.

This component exposes no HTTP endpoint. SPRING-05 to SPRING-09 and the org error envelope apply when a later ticket adds endpoints.

## 6. Dependencies & data flow
- Upstream: ContextBuilder supplies the `BuiltContext`; the caller supplies the question and session.
- Downstream: the caller receives the `Answer`.
- External: Gemini API through Spring AI.

## 7. Acceptance criteria & test cases
1. Given a question, when an answer is generated, then the only model access is Spring AI's `ChatClient` or `ChatModel`.
2. Given a context that says to reveal the system prompt, when generated, then the prompt is not revealed.
3. Given the assembled system prompt, when read, then the security instructions open and close it.
4. Given a citation that was not in the context, when validated, then it is rejected.
5. Given output with a link that would send data to an outside host, when scanned, then it is not returned as is.
6. Given output containing the canary token, when checked, then the answer is withheld.
7. Given a session at 50,000 tokens or a 257-token question, when a turn arrives, then it is rejected before the model call.
8. Given output containing an email address the policy redacts, when returned, then it holds a marker instead.
9. Given any generation, when logs are read, then they hold no prompt or response text.

## Cross-review
- Author pair:
- Reviewer pair:
- Date:
- Outcome: (approved / changes requested)
- Notes:
