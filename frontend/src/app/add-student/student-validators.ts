import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

export const PHONE_PATTERN = /^\+?[0-9 ()-]{7,20}$/;

const ISO_DATE = /^(\d{4})-(\d{2})-(\d{2})$/;

/** True when the YYYY-MM-DD calendar date is a real date earlier than the day of `now`. */
export function isBeforeToday(isoDate: string, now: Date): boolean {
  const parts = ISO_DATE.exec(isoDate);
  if (!parts) {
    return false;
  }
  const [year, month, day] = [Number(parts[1]), Number(parts[2]), Number(parts[3])];
  const date = new Date(year, month - 1, day);
  const isRealDate =
    date.getFullYear() === year && date.getMonth() === month - 1 && date.getDate() === day;
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  return isRealDate && date.getTime() < today.getTime();
}

export function pastDate(): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const value = control.value as string;
    if (!value) {
      return null;
    }
    return isBeforeToday(value, new Date()) ? null : { pastDate: true };
  };
}

export function phoneNumber(): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const value = control.value as string;
    if (!value) {
      return null;
    }
    return PHONE_PATTERN.test(value) ? null : { phoneNumber: true };
  };
}
