package com.example.students.error;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Test-only controller that triggers each error path. */
@RestController
public class ProbeController {

  public record ProbeRequest(
      @NotBlank(message = "Name is required") String name,
      @NotNull(message = "When is required") LocalDate when) {}

  @PostMapping(value = "/probe", consumes = "application/json")
  public String probe(@Valid @RequestBody ProbeRequest request) {
    return "ok";
  }

  @GetMapping("/probe/conflict")
  public String conflict() {
    throw new ConflictError(
        "SOME_CONFLICT", "Conflict happened", List.of(new FieldIssue("thing", "Already there")));
  }

  @GetMapping("/probe/integrity")
  public String integrity() {
    throw new DataIntegrityViolationException(
        "could not execute statement",
        new IllegalStateException("Violation of UNIQUE KEY constraint 'uq_students_email'"));
  }

  @GetMapping("/probe/other-integrity")
  public String otherIntegrity() {
    throw new DataIntegrityViolationException(
        "could not execute statement", new IllegalStateException("some other constraint"));
  }

  @GetMapping("/probe/framework-5xx")
  public String frameworkServerError() {
    throw new ErrorResponseException(
        HttpStatus.SERVICE_UNAVAILABLE, new IllegalStateException("probe outage"));
  }

  @GetMapping("/probe/boom")
  public String boom() {
    throw new IllegalStateException("secret internal detail");
  }
}
