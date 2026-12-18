import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { API_BASE_URL } from './api-base-url';
import { CreateStudentRequest, StudentResponse } from './student-models';

interface Envelope<T> {
  data: T;
}

/** The only place in the app that calls the backend. */
@Injectable({ providedIn: 'root' })
export class ApiClient {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = inject(API_BASE_URL);

  createStudent(request: CreateStudentRequest): Observable<StudentResponse> {
    return this.http
      .post<Envelope<StudentResponse>>(`${this.baseUrl}/api/students`, request)
      .pipe(map((envelope) => envelope.data));
  }
}
