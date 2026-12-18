import { Course, Gender } from '../core/api/student-models';

export interface Option<T extends string> {
  code: T;
  label: string;
}

export const GENDER_OPTIONS: readonly Option<Gender>[] = [
  { code: 'MALE', label: 'Male' },
  { code: 'FEMALE', label: 'Female' },
  { code: 'OTHER', label: 'Other' },
];

export const COURSE_OPTIONS: readonly Option<Course>[] = [
  { code: 'COMPUTER_SCIENCE', label: 'Computer Science' },
  { code: 'INFORMATION_TECHNOLOGY', label: 'Information Technology' },
  { code: 'BUSINESS_ADMINISTRATION', label: 'Business Administration' },
  { code: 'MECHANICAL_ENGINEERING', label: 'Mechanical Engineering' },
  { code: 'ELECTRICAL_ENGINEERING', label: 'Electrical Engineering' },
];
