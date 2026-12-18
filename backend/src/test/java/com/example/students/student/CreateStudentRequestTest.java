package com.example.students.student;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.students.student.StudentDto.CreateStudentRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class CreateStudentRequestTest {

  private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

  private static CreateStudentRequest withEmail(String email) {
    return new CreateStudentRequest(
        "Test",
        "Student",
        email,
        "+1 555 0100",
        LocalDate.of(2004, 5, 17),
        Gender.FEMALE,
        Course.COMPUTER_SCIENCE,
        LocalDate.of(2027, 1, 10));
  }

  @Test
  void emailIsTrimmedAndLowercasedOnConstruction() {
    assertThat(withEmail("  Test@Example.COM ").email()).isEqualTo("test@example.com");
  }

  @Test
  void lengthLimitAppliesToTheLowercasedEmailThatIsStored() {
    // U+0130 lowercases to two characters, so 254 characters become 255 once stored.
    String local = "\u0130" + "a".repeat(254 - 1 - "@example.com".length());
    CreateStudentRequest request = withEmail(local + "@example.com");

    assertThat(request.email()).hasSize(255);
    assertThat(validator.validateProperty(request, "email"))
        .anyMatch(violation -> violation.getMessage().contains("at most 254"));
  }
}
