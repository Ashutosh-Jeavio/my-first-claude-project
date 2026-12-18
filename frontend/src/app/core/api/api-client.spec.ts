import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { API_BASE_URL } from './api-base-url';
import { ApiClient } from './api-client';
import { apiInterceptor } from './api.interceptor';
import { CreateStudentRequest, StudentResponse } from './student-models';

describe('ApiClient', () => {
  const request: CreateStudentRequest = {
    firstName: 'Test',
    lastName: 'Student',
    email: 'test.student@example.com',
    phoneNumber: '+1 555 0100',
    dateOfBirth: '2004-05-17',
    gender: 'FEMALE',
    course: 'COMPUTER_SCIENCE',
    enrollmentDate: '2027-01-10',
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([apiInterceptor])),
        provideHttpClientTesting(),
        { provide: API_BASE_URL, useValue: 'http://backend.test' },
      ],
    });
  });

  it('posts the request to /api/students and unwraps the envelope data', () => {
    const response: StudentResponse = { ...request, id: 12, createdAt: '2026-12-18T10:49:35Z' };
    let received: StudentResponse | undefined;

    TestBed.inject(ApiClient)
      .createStudent(request)
      .subscribe((student) => (received = student));

    const http = TestBed.inject(HttpTestingController);
    const call = http.expectOne('http://backend.test/api/students');
    expect(call.request.method).toBe('POST');
    expect(call.request.body).toEqual(request);
    call.flush(
      { data: response, meta: { requestId: 'abc' } },
      { status: 201, statusText: 'Created' },
    );

    expect(received).toEqual(response);
    http.verify();
  });
});
