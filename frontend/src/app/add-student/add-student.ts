import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ApiClient } from '../core/api/api-client';
import { ApiError, GENERIC_ERROR_MESSAGE } from '../core/api/api-error';
import { CreateStudentRequest, Course, Gender } from '../core/api/student-models';
import { COURSE_OPTIONS, GENDER_OPTIONS, Option } from './student-options';
import { pastDate, phoneNumber } from './student-validators';

type FieldName = keyof CreateStudentRequest;

interface Field {
  name: FieldName;
  label: string;
  type: 'text' | 'email' | 'tel' | 'date' | 'select';
  options?: readonly Option<string>[];
}

const NAME_MAX_LENGTH = 100;
const EMAIL_MAX_LENGTH = 254;
const EMAIL_ALREADY_EXISTS = 'EMAIL_ALREADY_EXISTS';
const DUPLICATE_EMAIL_MESSAGE = 'A student with this email already exists';
const PHONE_MESSAGE =
  'Enter a valid phone number (7 to 20 digits, spaces, brackets or dashes, optional + at the start)';

export const FIELDS: readonly Field[] = [
  { name: 'firstName', label: 'First name', type: 'text' },
  { name: 'lastName', label: 'Last name', type: 'text' },
  { name: 'email', label: 'Email', type: 'email' },
  { name: 'phoneNumber', label: 'Phone number', type: 'tel' },
  { name: 'dateOfBirth', label: 'Date of birth', type: 'date' },
  { name: 'gender', label: 'Gender', type: 'select', options: GENDER_OPTIONS },
  { name: 'course', label: 'Course', type: 'select', options: COURSE_OPTIONS },
  { name: 'enrollmentDate', label: 'Enrollment date', type: 'date' },
];

@Component({
  selector: 'app-add-student',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './add-student.html',
})
export class AddStudent {
  private readonly api = inject(ApiClient);
  private readonly formBuilder = inject(FormBuilder).nonNullable;

  protected readonly fields = FIELDS;
  protected readonly isSaving = signal(false);
  protected readonly successMessage = signal<string | null>(null);
  protected readonly generalError = signal<string | null>(null);
  private readonly serverErrors = signal<Partial<Record<FieldName, string>>>({});

  protected readonly form = this.formBuilder.group({
    firstName: ['', [Validators.required, Validators.maxLength(NAME_MAX_LENGTH)]],
    lastName: ['', [Validators.required, Validators.maxLength(NAME_MAX_LENGTH)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(EMAIL_MAX_LENGTH)]],
    phoneNumber: ['', [Validators.required, phoneNumber()]],
    dateOfBirth: ['', [Validators.required, pastDate()]],
    gender: ['', [Validators.required]],
    course: ['', [Validators.required]],
    enrollmentDate: ['', [Validators.required]],
  });

  constructor() {
    const destroyRef = inject(DestroyRef);
    for (const field of FIELDS) {
      this.form.controls[field.name].valueChanges
        .pipe(takeUntilDestroyed(destroyRef))
        .subscribe(() => this.clearServerError(field.name));
    }
  }

  protected onSubmit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.isSaving()) {
      return;
    }
    this.isSaving.set(true);
    this.successMessage.set(null);
    this.generalError.set(null);
    this.serverErrors.set({});

    this.api.createStudent(this.buildRequest()).subscribe({
      next: (student) => {
        this.isSaving.set(false);
        this.successMessage.set(
          `Student ${student.firstName} ${student.lastName} was added (ID ${student.id}).`,
        );
        this.form.reset();
      },
      error: (failure: unknown) => {
        this.isSaving.set(false);
        this.showFailure(failure);
      },
    });
  }

  protected errorFor(name: FieldName): string | null {
    const serverError = this.serverErrors()[name];
    if (serverError) {
      return serverError;
    }
    const control = this.form.controls[name];
    if (!control.touched || !control.errors) {
      return null;
    }
    return this.clientMessage(name, control.errors);
  }

  private clientMessage(name: FieldName, errors: Record<string, unknown>): string {
    const label = this.labelOf(name);
    if (errors['required']) {
      return `${label} is required`;
    }
    if (errors['maxlength']) {
      return name === 'email'
        ? `Email must be at most ${EMAIL_MAX_LENGTH} characters`
        : `${label} must be 1 to ${NAME_MAX_LENGTH} characters`;
    }
    if (errors['email']) {
      return 'Enter a valid email address';
    }
    if (errors['phoneNumber']) {
      return PHONE_MESSAGE;
    }
    return 'Date of birth must be before today';
  }

  private labelOf(name: FieldName): string {
    return FIELDS.find((field) => field.name === name)?.label ?? name;
  }

  private buildRequest(): CreateStudentRequest {
    const value = this.form.getRawValue();
    return {
      firstName: value.firstName.trim(),
      lastName: value.lastName.trim(),
      email: value.email.trim(),
      phoneNumber: value.phoneNumber.trim(),
      dateOfBirth: value.dateOfBirth,
      gender: value.gender as Gender,
      course: value.course as Course,
      enrollmentDate: value.enrollmentDate,
    };
  }

  private showFailure(failure: unknown): void {
    if (!(failure instanceof ApiError) || ![400, 409].includes(failure.status)) {
      this.generalError.set(GENERIC_ERROR_MESSAGE);
      return;
    }
    const fieldErrors: Partial<Record<FieldName, string>> = {};
    const unplaced: string[] = [];
    for (const detail of failure.details) {
      if (this.isField(detail.field)) {
        fieldErrors[detail.field] = detail.issue;
        this.form.controls[detail.field].markAsTouched();
      } else {
        unplaced.push(detail.issue);
      }
    }
    if (failure.code === EMAIL_ALREADY_EXISTS && !fieldErrors.email) {
      fieldErrors.email = DUPLICATE_EMAIL_MESSAGE;
    }
    this.serverErrors.set(fieldErrors);
    const placed = Object.keys(fieldErrors).length > 0;
    if (unplaced.length > 0) {
      this.generalError.set(unplaced.join(' '));
    } else if (!placed) {
      this.generalError.set(GENERIC_ERROR_MESSAGE);
    }
  }

  private isField(name: string): name is FieldName {
    return FIELDS.some((field) => field.name === name);
  }

  private clearServerError(name: FieldName): void {
    if (!this.serverErrors()[name]) {
      return;
    }
    this.serverErrors.update((errors) => ({ ...errors, [name]: undefined }));
  }
}
