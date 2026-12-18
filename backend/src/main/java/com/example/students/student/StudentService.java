package com.example.students.student;

import com.example.students.error.ConflictError;
import com.example.students.error.FieldIssue;
import com.example.students.error.ValidationError;
import com.example.students.student.StudentDto.CreateStudentRequest;
import com.example.students.student.StudentDto.StudentResponse;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudentService {

  private static final Logger log = LoggerFactory.getLogger(StudentService.class);

  private final StudentRepository repository;
  private final Clock clock;

  public StudentService(StudentRepository repository, Clock clock) {
    this.repository = repository;
    this.clock = clock;
  }

  @Transactional
  public StudentResponse create(CreateStudentRequest request) {
    String email = request.email().toLowerCase(Locale.ROOT);
    requireDateOfBirthBeforeToday(request.dateOfBirth());
    if (repository.existsByEmail(email)) {
      throw emailTaken();
    }

    Student saved =
        repository.saveAndFlush(
            new Student(
                request.firstName(),
                request.lastName(),
                email,
                request.phoneNumber(),
                request.dateOfBirth(),
                request.gender(),
                request.course(),
                request.enrollmentDate()));

    log.atInfo().addKeyValue("studentId", saved.getId()).log("Student created");
    return StudentResponse.from(saved);
  }

  private void requireDateOfBirthBeforeToday(LocalDate dateOfBirth) {
    if (!dateOfBirth.isBefore(LocalDate.now(clock))) {
      throw new ValidationError(
          "The request is not valid",
          List.of(new FieldIssue("dateOfBirth", "Date of birth must be before today")));
    }
  }

  private static ConflictError emailTaken() {
    String message = "A student with this email already exists";
    return new ConflictError(
        "EMAIL_ALREADY_EXISTS", message, List.of(new FieldIssue("email", message)));
  }
}
