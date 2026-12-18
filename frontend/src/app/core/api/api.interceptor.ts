import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { catchError, throwError, timeout, TimeoutError } from 'rxjs';
import { ApiError, ApiErrorDetail } from './api-error';

export const REQUEST_TIMEOUT_MS = 10_000;

export const apiInterceptor: HttpInterceptorFn = (request, next) =>
  next(request).pipe(
    timeout(REQUEST_TIMEOUT_MS),
    catchError((failure: unknown) => throwError(() => toApiError(failure))),
  );

function toApiError(failure: unknown): ApiError {
  if (failure instanceof TimeoutError) {
    return new ApiError(0, 'TIMEOUT', []);
  }
  if (failure instanceof HttpErrorResponse) {
    if (failure.status === 0) {
      return new ApiError(0, 'NETWORK', []);
    }
    return new ApiError(failure.status, errorCode(failure.error), errorDetails(failure.error));
  }
  return new ApiError(0, 'NETWORK', []);
}

function errorBody(body: unknown): Record<string, unknown> | null {
  if (typeof body !== 'object' || body === null) {
    return null;
  }
  const error = (body as Record<string, unknown>)['error'];
  return typeof error === 'object' && error !== null ? (error as Record<string, unknown>) : null;
}

function errorCode(body: unknown): string | null {
  const code = errorBody(body)?.['code'];
  return typeof code === 'string' ? code : null;
}

function errorDetails(body: unknown): ApiErrorDetail[] {
  const details = errorBody(body)?.['details'];
  if (!Array.isArray(details)) {
    return [];
  }
  return details.filter(isDetail);
}

function isDetail(value: unknown): value is ApiErrorDetail {
  if (typeof value !== 'object' || value === null) {
    return false;
  }
  const detail = value as Record<string, unknown>;
  return typeof detail['field'] === 'string' && typeof detail['issue'] === 'string';
}
