import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ApiError, GENERIC_ERROR_MESSAGE } from './api-error';
import { apiInterceptor, REQUEST_TIMEOUT_MS } from './api.interceptor';

describe('apiInterceptor', () => {
  let http: HttpClient;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([apiInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    vi.useRealTimers();
    controller.verify();
  });

  function failureOf(): { error: ApiError | undefined } {
    const result: { error: ApiError | undefined } = { error: undefined };
    http.get('/x').subscribe({ error: (error: ApiError) => (result.error = error) });
    return result;
  }

  it('passes a successful response through untouched', () => {
    let received: unknown;
    http.get('/x').subscribe((body) => (received = body));

    controller.expectOne('/x').flush({ ok: true });

    expect(received).toEqual({ ok: true });
  });

  it('keeps the code and details of a 400 error body', () => {
    const result = failureOf();

    controller.expectOne('/x').flush(
      {
        error: {
          code: 'VALIDATION_ERROR',
          message: 'x',
          details: [{ field: 'email', issue: 'Enter a valid email address' }],
        },
      },
      { status: 400, statusText: 'Bad Request' },
    );

    expect(result.error).toBeInstanceOf(ApiError);
    expect(result.error?.status).toBe(400);
    expect(result.error?.code).toBe('VALIDATION_ERROR');
    expect(result.error?.details).toEqual([
      { field: 'email', issue: 'Enter a valid email address' },
    ]);
  });

  it('keeps the code of a 409 error body', () => {
    const result = failureOf();

    controller.expectOne('/x').flush(
      {
        error: {
          code: 'EMAIL_ALREADY_EXISTS',
          message: 'x',
          details: [{ field: 'email', issue: 'A student with this email already exists' }],
        },
      },
      { status: 409, statusText: 'Conflict' },
    );

    expect(result.error?.status).toBe(409);
    expect(result.error?.code).toBe('EMAIL_ALREADY_EXISTS');
  });

  it('turns a 500 with an HTML body into a generic ApiError, never raw server text', () => {
    const result = failureOf();

    controller
      .expectOne('/x')
      .flush('<html>Stack trace here</html>', { status: 500, statusText: 'Server Error' });

    expect(result.error?.status).toBe(500);
    expect(result.error?.code).toBeNull();
    expect(result.error?.details).toEqual([]);
    expect(result.error?.message).toBe(GENERIC_ERROR_MESSAGE);
    expect(result.error?.message).not.toContain('Stack trace');
  });

  it('turns a 500 with an empty body into a generic ApiError', () => {
    const result = failureOf();

    controller.expectOne('/x').flush(null, { status: 500, statusText: 'Server Error' });

    expect(result.error?.code).toBeNull();
    expect(result.error?.details).toEqual([]);
  });

  it('ignores a malformed details value in the error body', () => {
    const result = failureOf();

    controller
      .expectOne('/x')
      .flush({ error: { code: 'X', details: 'nope' } }, { status: 400, statusText: 'Bad Request' });

    expect(result.error?.code).toBe('X');
    expect(result.error?.details).toEqual([]);
  });

  it('maps a failure with no response to NETWORK', () => {
    const result = failureOf();

    controller.expectOne('/x').error(new ProgressEvent('error'));

    expect(result.error?.status).toBe(0);
    expect(result.error?.code).toBe('NETWORK');
  });

  it('maps no response within 10 seconds to TIMEOUT', () => {
    vi.useFakeTimers();
    const result = failureOf();
    controller.expectOne('/x');

    vi.advanceTimersByTime(REQUEST_TIMEOUT_MS + 1);

    expect(REQUEST_TIMEOUT_MS).toBe(10_000);
    expect(result.error?.status).toBe(0);
    expect(result.error?.code).toBe('TIMEOUT');
  });
});
