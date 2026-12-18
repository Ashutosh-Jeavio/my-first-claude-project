import { ApiError, GENERIC_ERROR_MESSAGE } from './api-error';

describe('ApiError', () => {
  it('exposes status, code, details and the generic message', () => {
    const error = new ApiError(400, 'VALIDATION_ERROR', [{ field: 'email', issue: 'Bad' }]);

    expect(error).toBeInstanceOf(Error);
    expect(error.status).toBe(400);
    expect(error.code).toBe('VALIDATION_ERROR');
    expect(error.details).toEqual([{ field: 'email', issue: 'Bad' }]);
    expect(error.message).toBe(GENERIC_ERROR_MESSAGE);
    expect(GENERIC_ERROR_MESSAGE).toBe('Something went wrong. Please try again.');
  });
});
