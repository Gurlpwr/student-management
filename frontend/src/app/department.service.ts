import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../environments/environment';
import { Department, DepartmentInput } from './department.model';

@Injectable({ providedIn: 'root' })
export class DepartmentService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${environment.apiBaseUrl}/Depatment`;

  getAll(): Observable<Department[]> {
    return this.http.get<Department[]>(`${this.apiUrl}/getAllDepartment`);
  }

  create(department: DepartmentInput): Observable<Department> {
    return this.http.post<Department>(`${this.apiUrl}/createDepartment`, department);
  }

  update(department: Department): Observable<Department> {
    return this.http.put<Department>(`${this.apiUrl}/updateDepartment`, department);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/deleteDepartment/${id}`);
  }
}
