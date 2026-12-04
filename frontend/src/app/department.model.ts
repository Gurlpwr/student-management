export interface Department {
  idDepartment: number;
  name: string;
  location: string;
  phone: string;
  head: string;
}

export type DepartmentInput = Omit<Department, 'idDepartment'>;
