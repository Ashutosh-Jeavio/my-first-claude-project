package com.capstone.rag.generation;

import com.capstone.rag.config.Sha256;
import com.capstone.rag.screening.EntityType;
import com.capstone.rag.screening.RedactionResult;
import com.capstone.rag.screening.SensitiveDataRedactor;
import com.capstone.rag.screening.TextNormalizer;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.stereotype.Component;

/**
 * The one call to the model, with the checks every output goes through (PI-20). The model and its
 * parameters come from configuration only.
 */
@Component
class CheckedModelCall {

  private static final Pattern NOT_ALPHANUMERIC = Pattern.compile("[^a-z0-9]");
  private static final Logger LOG = LoggerFactory.getLogger(CheckedModelCall.class);
  private static final Logger SECURITY = LoggerFactory.getLogger("SECURITY");

  private final ChatClient client;
  private final PromptTemplates templates;
  private final SensitiveDataRedactor redactor;

  CheckedModelCall(ChatModel model, PromptTemplates templates, SensitiveDataRedactor redactor) {
    this.client = ChatClient.create(model);
    this.templates = templates;
    this.redactor = redactor;
  }

  String call(String system, String user) {
    String output = complete(system, user);
    String hash = Sha256.hex(output);
    if (NOT_ALPHANUMERIC
        .matcher(TextNormalizer.normalize(output))
        .replaceAll("")
        .contains(templates.canary())) {
      throw withheld(AnswerWithheldException.Reason.CANARY, hash);
    }
    if (redactor.redact(output).counts().containsKey(EntityType.SECRET.name())) {
      throw withheld(AnswerWithheldException.Reason.SECRET, hash);
    }
    String withoutLinks = LinkRemover.remove(output);
    RedactionResult redaction = redactor.redact(withoutLinks);
    if (!redaction.text().equals(output)) {
      SECURITY.warn(
          "event=answer_changed outputHash={} linksRemoved={} redactions={}",
          hash,
          !withoutLinks.equals(output),
          redaction.counts());
    }
    return redaction.text();
  }

  private String complete(String system, String user) {
    String output;
    try {
      output =
          client
              .prompt()
              .messages(new SystemMessage(system), new UserMessage(user))
              .call()
              .content();
    } catch (RuntimeException failure) {
      // The class only: a provider's message can quote the prompt.
      LOG.error("Model call failed: error={}", failure.getClass().getSimpleName());
      throw new GenerationFailedException();
    }
    if (output == null || output.isBlank()) {
      throw new GenerationFailedException();
    }
    return output;
  }

  private static AnswerWithheldException withheld(
      AnswerWithheldException.Reason reason, String hash) {
    SECURITY.error("event=answer_withheld reason={} outputHash={}", reason, hash);
    return new AnswerWithheldException(reason);
  }
}
