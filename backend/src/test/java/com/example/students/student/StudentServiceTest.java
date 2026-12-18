package com.example.students.student;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.students.error.ConflictError;
import com.example.students.error.ValidationError;
import com.example.students.student.StudentDto.CreateStudentRequest;
import com.example.students.student.StudentDto.StudentResponse;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class StudentServiceTest {

  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-12-18T10:00:00Z"), ZoneOffset.UTC);

  @Mock private StudentRepository repository;

  private StudentService service;

  @BeforeEach
  void setUp() {
    service = new StudentService(repository, CLOCK);
  }

  private static CreateStudentRequest request(String email, LocalDate dateOfBirth) {
    return new CreateStudentRequest(
        "Test",
        "Student",
        email,
        "+1 555 0100",
        dateOfBirth,
        Gender.FEMALE,
        Course.COMPUTER_SCIENCE,
        LocalDate.of(2027, 1, 10));
  }

  private void saveAssignsId(long id) {
    when(repository.saveAndFlush(any(Student.class)))
        .thenAnswer(invocation -> {
          Student student = invocation.getArgument(0);
          ReflectionTestUtils.setField(student, "id", id);
          student.onCreate();
          return student;
        });
  }

  @Test
  void savesValidStudentAndReturnsId() {
    saveAssignsId(12L);

    StudentResponse response =
        service.create(request("test.student@example.com", LocalDate.of(2004, 5, 17)));

    assertThat(response.id()).isEqualTo(12L);
    assertThat(response.email()).isEqualTo("test.student@example.com");
    assertThat(response.firstName()).isEqualTo("Test");
    assertThat(response.course()).isEqualTo(Course.COMPUTER_SCIENCE);
    assertThat(response.createdAt()).isNotNull();
  }

  @Test
  void storesEmailTrimmedAndLowercase() {
    saveAssignsId(1L);

    service.create(request("  Test@Example.COM ", LocalDate.of(2004, 5, 17)));

    ArgumentCaptor<Student> saved = ArgumentCaptor.forClass(Student.class);
    verify(repository).saveAndFlush(saved.capture());
    assertThat(saved.getValue().getEmail()).isEqualTo("test@example.com");
  }

  @Test
  void duplicateCheckUsesNormalisedEmail() {
    saveAssignsId(1L);

    service.create(request("  Test@Example.COM ", LocalDate.of(2004, 5, 17)));

    verify(repository).existsByEmail("test@example.com");
  }

  @Test
  void duplicateEmailThrowsConflictAndSavesNothing() {
    when(repository.existsByEmail("test@example.com")).thenReturn(true);

    assertThatThrownBy(() -> service.create(request("Test@example.com", LocalDate.of(2004, 5, 17))))
        .isInstanceOfSatisfying(
            ConflictError.class,
            error -> {
              assertThat(error.code()).isEqualTo("EMAIL_ALREADY_EXISTS");
              assertThat(error.details()).hasSize(1);
              assertThat(error.details().get(0).field()).isEqualTo("email");
              assertThat(error.details().get(0).issue())
                  .isEqualTo("A student with this email already exists");
            });
    verify(repository, never()).saveAndFlush(any());
  }

  @Test
  void dateOfBirthTodayOrFutureThrowsValidationError() {
    for (LocalDate bad : new LocalDate[] {LocalDate.of(2026, 12, 18), LocalDate.of(2026, 12, 19)}) {
      assertThatThrownBy(() -> service.create(request("a@example.com", bad)))
          .isInstanceOfSatisfying(
              ValidationError.class,
              error -> {
                assertThat(error.details()).hasSize(1);
                assertThat(error.details().get(0).field()).isEqualTo("dateOfBirth");
                assertThat(error.details().get(0).issue())
                    .isEqualTo("Date of birth must be before today");
              });
    }
    verify(repository, never()).saveAndFlush(any());
  }

  @Test
  void dateOfBirthYesterdayIsAccepted() {
    saveAssignsId(2L);

    StudentResponse response = service.create(request("a@example.com", LocalDate.of(2026, 12, 17)));

    assertThat(response.dateOfBirth()).isEqualTo(LocalDate.of(2026, 12, 17));
  }

  @Test
  void futureEnrollmentDateIsAccepted() {
    saveAssignsId(3L);

    StudentResponse response = service.create(request("a@example.com", LocalDate.of(2004, 5, 17)));

    assertThat(response.enrollmentDate()).isEqualTo(LocalDate.of(2027, 1, 10));
  }
}
