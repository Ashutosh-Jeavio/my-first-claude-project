import { FormControl } from '@angular/forms';
import { isBeforeToday, pastDate, phoneNumber } from './student-validators';

describe('student validators', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date(2026, 11, 18, 10, 0, 0));
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  describe('isBeforeToday', () => {
    const now = new Date(2026, 11, 18, 10, 0, 0);

    it('accepts a past date', () => {
      expect(isBeforeToday('2026-12-17', now)).toBe(true);
    });

    it('rejects today and the future', () => {
      expect(isBeforeToday('2026-12-18', now)).toBe(false);
      expect(isBeforeToday('2026-12-19', now)).toBe(false);
    });

    it('rejects text that is not a date', () => {
      expect(isBeforeToday('not-a-date', now)).toBe(false);
    });

    it('rejects a date that does not exist', () => {
      expect(isBeforeToday('2026-02-30', now)).toBe(false);
    });

    it('still counts yesterday late in the evening as before today', () => {
      expect(isBeforeToday('2026-12-17', new Date(2026, 11, 18, 23, 59, 59))).toBe(true);
    });
  });

  describe('pastDate()', () => {
    it('flags today and a future date', () => {
      expect(pastDate()(new FormControl('2026-12-18'))).toEqual({ pastDate: true });
      expect(pastDate()(new FormControl('2027-01-01'))).toEqual({ pastDate: true });
    });

    it('accepts a past date and an empty value', () => {
      expect(pastDate()(new FormControl('2004-05-17'))).toBeNull();
      expect(pastDate()(new FormControl(''))).toBeNull();
    });
  });

  describe('phoneNumber()', () => {
    it('accepts common formats', () => {
      for (const valid of ['+1 555 0100', '(555) 010-0100', '5550100']) {
        expect(phoneNumber()(new FormControl(valid))).toBeNull();
      }
    });

    it('rejects text, too short, too long and a doubled plus', () => {
      for (const invalid of ['abc', '123456', '1'.repeat(21), '++15550100']) {
        expect(phoneNumber()(new FormControl(invalid))).toEqual({ phoneNumber: true });
      }
    });

    it('treats an empty value as valid so required handles it', () => {
      expect(phoneNumber()(new FormControl(''))).toBeNull();
    });
  });
});
