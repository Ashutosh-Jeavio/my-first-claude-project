import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Subject, of, throwError } from 'rxjs';
import { ApiClient } from '../core/api/api-client';
import { ApiError } from '../core/api/api-error';
import { CreateStudentRequest, StudentResponse } from '../core/api/student-models';
import { AddStudent } from './add-student';

const LABELS: Record<keyof CreateStudentRequest, string> = {
  firstName: 'First name',
  lastName: 'Last name',
  email: 'Email',
  phoneNumber: 'Phone number',
  dateOfBirth: 'Date of birth',
  gender: 'Gender',
  course: 'Course',
  enrollmentDate: 'Enrollment date',
};

const VALID_VALUES: Record<keyof CreateStudentRequest, string> = {
  firstName: 'Test',
  lastName: 'Student',
  email: 'test.student@example.com',
  phoneNumber: '+1 555 0100',
  dateOfBirth: '2004-05-17',
  gender: 'FEMALE',
  course: 'COMPUTER_SCIENCE',
  enrollmentDate: '2027-01-10',
};

const STORED: StudentResponse = {
  id: 12,
  firstName: 'Test',
  lastName: 'Student',
  email: 'test.student@example.com',
  phoneNumber: '+1 555 0100',
  dateOfBirth: '2004-05-17',
  gender: 'FEMALE',
  course: 'COMPUTER_SCIENCE',
  enrollmentDate: '2027-01-10',
  createdAt: '2026-12-18T10:49:35Z',
};

function todayIso(): string {
  const now = new Date();
  const month = String(now.getMonth() + 1).padStart(2, '0');
  const day = String(now.getDate()).padStart(2, '0');
  return `${now.getFullYear()}-${month}-${day}`;
}

describe('AddStudent', () => {
  let api: { createStudent: ReturnType<typeof vi.fn> };
  let fixture: ComponentFixture<AddStudent>;
  let root: HTMLElement;

  beforeEach(async () => {
    api = { createStudent: vi.fn() };
    await TestBed.configureTestingModule({
      imports: [AddStudent],
      providers: [{ provide: ApiClient, useValue: api }],
    }).compileComponents();
    fixture = TestBed.createComponent(AddStudent);
    root = fixture.nativeElement as HTMLElement;
    await fixture.whenStable();
  });

  function control(name: keyof CreateStudentRequest): HTMLInputElement | HTMLSelectElement {
    const label = Array.from(root.querySelectorAll('label')).find(
      (candidate) => candidate.textContent?.trim() === LABELS[name],
    );
    const target = label ? root.querySelector(`#${label.getAttribute('for')}`) : null;
    if (!target) {
      throw new Error(`No control labelled "${LABELS[name]}"`);
    }
    return target as HTMLInputElement | HTMLSelectElement;
  }

  async function type(name: keyof CreateStudentRequest, value: string): Promise<void> {
    const element = control(name);
    element.value = value;
    element.dispatchEvent(new Event(element instanceof HTMLSelectElement ? 'change' : 'input'));
    element.dispatchEvent(new Event('blur'));
    await fixture.whenStable();
  }

  async function fillValid(overrides: Partial<Record<keyof CreateStudentRequest, string>> = {}) {
    const values = { ...VALID_VALUES, ...overrides };
    for (const name of Object.keys(values) as (keyof CreateStudentRequest)[]) {
      await type(name, values[name]);
    }
  }

  function saveButton(): HTMLButtonElement {
    return root.querySelector('button[type="submit"]') as HTMLButtonElement;
  }

  async function clickSave(): Promise<void> {
    saveButton().click();
    await fixture.whenStable();
  }

  function fieldError(name: keyof CreateStudentRequest): string | null {
    const label = Array.from(root.querySelectorAll('label')).find(
      (candidate) => candidate.textContent?.trim() === LABELS[name],
    );
    const id = label?.getAttribute('for');
    return root.querySelector(`#${id}-error`)?.textContent?.trim() ?? null;
  }

  function liveRegionText(): string {
    return Array.from(root.querySelectorAll('[aria-live]'))
      .map((region) => region.textContent?.trim() ?? '')
      .join(' ');
  }

  it('submittingEmptyShowsRequiredErrorOnEveryFieldAndCallsNoApi', async () => {
    await clickSave();

    for (const name of Object.keys(LABELS) as (keyof CreateStudentRequest)[]) {
      expect(fieldError(name)).toBe(`${LABELS[name]} is required`);
    }
    expect(api.createStudent).not.toHaveBeenCalled();
  });

  it('malformedEmailAndFutureDateOfBirthShowTheirMessages', async () => {
    await fillValid({ email: 'not-an-email', dateOfBirth: '2999-01-01' });
    await clickSave();

    expect(fieldError('email')).toBe('Enter a valid email address');
    expect(fieldError('dateOfBirth')).toBe('Date of birth must be before today');
    expect(api.createStudent).not.toHaveBeenCalled();
  });

  it('todayAsDateOfBirthIsRejected', async () => {
    await fillValid({ dateOfBirth: todayIso() });
    await clickSave();

    expect(fieldError('dateOfBirth')).toBe('Date of birth must be before today');
    expect(api.createStudent).not.toHaveBeenCalled();
  });

  it('rejectsALongNameAndABadPhoneNumberWithTheirMessages', async () => {
    await fillValid({ firstName: 'a'.repeat(101), phoneNumber: 'abc' });
    await clickSave();

    expect(fieldError('firstName')).toBe('First name must be 1 to 100 characters');
    expect(fieldError('phoneNumber')).toBe(
      'Enter a valid phone number (7 to 20 digits, spaces, brackets or dashes, optional + at the start)',
    );
  });

  it('validSubmitCallsCreateStudentWithTheExpectedPayload', async () => {
    api.createStudent.mockReturnValue(of(STORED));
    await fillValid({ firstName: '  Test ', email: ' test.student@example.com ' });

    await clickSave();

    expect(api.createStudent).toHaveBeenCalledTimes(1);
    expect(api.createStudent).toHaveBeenCalledWith(VALID_VALUES);
    expect(liveRegionText()).toContain('Student Test Student was added (ID 12).');
    for (const name of Object.keys(LABELS) as (keyof CreateStudentRequest)[]) {
      expect(control(name).value).toBe('');
    }
    expect(fieldError('firstName')).toBeNull();
  });

  it('saveIsDisabledWhileSavingAndOnlyOneRequestIsSent', async () => {
    const pending = new Subject<StudentResponse>();
    api.createStudent.mockReturnValue(pending);
    await fillValid();

    await clickSave();
    expect(saveButton().disabled).toBe(true);
    saveButton().click();
    root.querySelector('form')?.dispatchEvent(new Event('submit'));
    await fixture.whenStable();

    expect(api.createStudent).toHaveBeenCalledTimes(1);

    pending.next(STORED);
    pending.complete();
    await fixture.whenStable();
    expect(saveButton().disabled).toBe(false);
  });

  it('badRequestDetailsLandOnTheMatchingFields', async () => {
    api.createStudent.mockReturnValue(
      throwError(
        () =>
          new ApiError(400, 'VALIDATION_ERROR', [
            { field: 'lastName', issue: 'Last name must be 1 to 100 characters' },
          ]),
      ),
    );
    await fillValid();

    await clickSave();

    expect(fieldError('lastName')).toBe('Last name must be 1 to 100 characters');
    expect(fieldError('firstName')).toBeNull();
  });

  it('badRequestDetailForAnUnknownFieldGoesToTheGeneralError', async () => {
    api.createStudent.mockReturnValue(
      throwError(
        () =>
          new ApiError(400, 'VALIDATION_ERROR', [{ field: 'nickname', issue: 'Unknown field' }]),
      ),
    );
    await fillValid();

    await clickSave();

    expect(liveRegionText()).toContain('Unknown field');
    expect(fieldError('firstName')).toBeNull();
  });

  it('duplicateEmailShowsTheMessageUnderEmail', async () => {
    api.createStudent.mockReturnValue(
      throwError(
        () =>
          new ApiError(409, 'EMAIL_ALREADY_EXISTS', [
            { field: 'email', issue: 'A student with this email already exists' },
          ]),
      ),
    );
    await fillValid();

    await clickSave();

    expect(fieldError('email')).toBe('A student with this email already exists');
  });

  it('serverErrorAndTimeoutShowTheGenericMessageAndKeepTheValues', async () => {
    await fillValid();

    for (const failure of [new ApiError(500, null, []), new ApiError(0, 'TIMEOUT', [])]) {
      api.createStudent.mockReturnValueOnce(throwError(() => failure));
      await clickSave();

      expect(liveRegionText()).toContain('Something went wrong. Please try again.');
      expect(control('email').value).toBe('test.student@example.com');
      expect(saveButton().disabled).toBe(false);
    }
  });

  it('serverFieldErrorClearsWhenTheUserEditsTheField', async () => {
    api.createStudent.mockReturnValue(
      throwError(
        () =>
          new ApiError(409, 'EMAIL_ALREADY_EXISTS', [
            { field: 'email', issue: 'A student with this email already exists' },
          ]),
      ),
    );
    await fillValid();
    await clickSave();
    expect(fieldError('email')).not.toBeNull();

    await type('email', 'other.student@example.com');

    expect(fieldError('email')).toBeNull();
  });

  it('labelsAndLiveRegion', async () => {
    for (const name of Object.keys(LABELS) as (keyof CreateStudentRequest)[]) {
      expect(control(name)).toBeTruthy();
    }
    expect(root.querySelector('[aria-live]')).not.toBeNull();

    api.createStudent.mockReturnValue(of(STORED));
    await fillValid();
    await clickSave();
    const region = root.querySelector('[aria-live]') as HTMLElement;
    expect(region.textContent).toContain('was added');
  });
});
