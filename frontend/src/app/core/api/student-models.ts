export type Gender = 'MALE' | 'FEMALE' | 'OTHER';

export type Course =
  | 'COMPUTER_SCIENCE'
  | 'INFORMATION_TECHNOLOGY'
  | 'BUSINESS_ADMINISTRATION'
  | 'MECHANICAL_ENGINEERING'
  | 'ELECTRICAL_ENGINEERING';

export interface CreateStudentRequest {
  firstName: string;
  lastName: string;
  email: string;
  phoneNumber: string;
  dateOfBirth: string;
  gender: Gender;
  course: Course;
  enrollmentDate: string;
}

export interface StudentResponse extends CreateStudentRequest {
  id: number;
  createdAt: string;
}
