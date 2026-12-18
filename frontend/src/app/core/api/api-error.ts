export interface ApiErrorDetail {
  field: string;
  issue: string;
}

export const GENERIC_ERROR_MESSAGE = 'Something went wrong. Please try again.';

/** The only error type the rest of the app sees from the backend. `status` 0 means no response. */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string | null,
    readonly details: ApiErrorDetail[],
  ) {
    super(GENERIC_ERROR_MESSAGE);
    this.name = 'ApiError';
  }
}
