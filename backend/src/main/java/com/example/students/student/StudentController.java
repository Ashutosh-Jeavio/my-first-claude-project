package com.example.students.student;

import com.example.students.error.ErrorResponse;
import com.example.students.student.StudentDto.CreateStudentRequest;
import com.example.students.student.StudentDto.StudentResponse;
import com.example.students.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/students")
public class StudentController {

  private final StudentService service;

  public StudentController(StudentService service) {
    this.service = service;
  }

  @Operation(
      summary = "Add a student",
      description = "Public endpoint. Every field is required. The email is unique, ignoring case.")
  @ApiResponses({
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
        responseCode = "201",
        description = "Student created"),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
        responseCode = "400",
        description = "A field is missing or invalid (VALIDATION_ERROR)",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
        responseCode = "409",
        description = "A student with this email already exists (EMAIL_ALREADY_EXISTS)",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
        responseCode = "415",
        description = "The body is not application/json (UNSUPPORTED_MEDIA_TYPE)",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
        responseCode = "500",
        description = "Unexpected error (INTERNAL_ERROR)",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  })
  @PostMapping(consumes = "application/json")
  public ResponseEntity<ApiResponse<StudentResponse>> create(
      @Valid @RequestBody CreateStudentRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.of(service.create(request)));
  }
}
