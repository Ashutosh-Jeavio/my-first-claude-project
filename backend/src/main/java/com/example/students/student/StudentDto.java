package com.example.students.student;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Locale;

/** Request and response shapes of the student API. */
public final class StudentDto {

  private StudentDto() {}

  /**
   * Text fields are trimmed (and the email lowercased) on construction so validation and storage
   * see the same value.
   */
  public record CreateStudentRequest(
      @NotBlank(message = "First name is required")
          @Size(max = 100, message = "First name must be 1 to 100 characters")
          String firstName,
      @NotBlank(message = "Last name is required")
          @Size(max = 100, message = "Last name must be 1 to 100 characters")
          String lastName,
      @NotBlank(message = "Email is required")
          @Email(message = "Enter a valid email address")
          @Size(max = 254, message = "Email must be at most 254 characters")
          String email,
      @NotBlank(message = "Phone number is required")
          @Pattern(
              regexp = "^\\+?[0-9 ()-]{7,20}$",
              message =
                  "Enter a valid phone number (7 to 20 digits, spaces, brackets or dashes,"
                      + " optional + at the start)")
          String phoneNumber,
      @NotNull(message = "Date of birth is required") LocalDate dateOfBirth,
      @NotNull(message = "Gender is required") Gender gender,
      @NotNull(message = "Course is required") Course course,
      @NotNull(message = "Enrollment date is required") LocalDate enrollmentDate) {

    public CreateStudentRequest {
      firstName = trim(firstName);
      lastName = trim(lastName);
      email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
      phoneNumber = trim(phoneNumber);
    }

    private static String trim(String value) {
      return value == null ? null : value.strip();
    }
  }

  /** An explicit allowlist of what leaves the API. */
  public record StudentResponse(
      Long id,
      String firstName,
      String lastName,
      String email,
      String phoneNumber,
      LocalDate dateOfBirth,
      Gender gender,
      Course course,
      LocalDate enrollmentDate,
      OffsetDateTime createdAt) {

    static StudentResponse from(Student student) {
      return new StudentResponse(
          student.getId(),
          student.getFirstName(),
          student.getLastName(),
          student.getEmail(),
          student.getPhoneNumber(),
          student.getDateOfBirth(),
          student.getGender(),
          student.getCourse(),
          student.getEnrollmentDate(),
          student.getCreatedAt());
    }
  }
}
