package com.example.students.student;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.students.TestcontainersConfiguration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class StudentSchemaIntegrationTest {

  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private StudentRepository repository;

  private static Student student(String email) {
    return new Student(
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
  void idIsPrimaryKeyAndEmailIsUnique() {
    List<Map<String, Object>> constraints =
        jdbcTemplate.queryForList(
            "SELECT CONSTRAINT_NAME, CONSTRAINT_TYPE FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS"
                + " WHERE TABLE_NAME = 'students'");

    assertThat(constraints)
        .anySatisfy(row -> {
          assertThat(row.get("CONSTRAINT_NAME")).isEqualTo("pk_students");
          assertThat(row.get("CONSTRAINT_TYPE")).isEqualTo("PRIMARY KEY");
        })
        .anySatisfy(row -> {
          assertThat(row.get("CONSTRAINT_NAME")).isEqualTo("uq_students_email");
          assertThat(row.get("CONSTRAINT_TYPE")).isEqualTo("UNIQUE");
        });
  }

  @Test
  void savesAndReloadsEveryField() {
    Student saved = repository.saveAndFlush(student("reload@example.com"));

    Student loaded = repository.findById(saved.getId()).orElseThrow();

    assertThat(loaded.getId()).isPositive();
    assertThat(loaded.getFirstName()).isEqualTo("Test");
    assertThat(loaded.getLastName()).isEqualTo("Student");
    assertThat(loaded.getEmail()).isEqualTo("reload@example.com");
    assertThat(loaded.getPhoneNumber()).isEqualTo("+1 555 0100");
    assertThat(loaded.getDateOfBirth()).isEqualTo(LocalDate.of(2004, 5, 17));
    assertThat(loaded.getGender()).isEqualTo(Gender.FEMALE);
    assertThat(loaded.getCourse()).isEqualTo(Course.COMPUTER_SCIENCE);
    assertThat(loaded.getEnrollmentDate()).isEqualTo(LocalDate.of(2027, 1, 10));
    assertThat(loaded.getCreatedAt()).isNotNull();
  }

  @Test
  void rejectsDuplicateEmailAtDatabaseLevel() {
    repository.saveAndFlush(student("dup@example.com"));

    assertThatThrownBy(() -> repository.saveAndFlush(student("dup@example.com")))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void existsByEmailFindsStoredEmail() {
    repository.saveAndFlush(student("exists@example.com"));

    assertThat(repository.existsByEmail("exists@example.com")).isTrue();
    assertThat(repository.existsByEmail("missing@example.com")).isFalse();
  }

  @Test
  void rejectsCourseOutsideTheList() {
    assertThatThrownBy(() -> insertRaw("PHYSICS", "MALE", "course@example.com"))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("ck_students_course");
  }

  @Test
  void rejectsGenderOutsideTheList() {
    assertThatThrownBy(() -> insertRaw("COMPUTER_SCIENCE", "X", "gender@example.com"))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("ck_students_gender");
  }

  private void insertRaw(String course, String gender, String email) {
    jdbcTemplate.update(
        "INSERT INTO students (first_name, last_name, email, phone_number, date_of_birth,"
            + " gender, course, enrollment_date) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
        "Test",
        "Student",
        email,
        "5550100",
        LocalDate.of(2004, 5, 17),
        gender,
        course,
        LocalDate.of(2027, 1, 10));
  }
}
