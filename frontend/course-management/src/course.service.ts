import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
export interface CourseInput { name: string; code: string; credit: number; description: string; }
export interface Course extends CourseInput { idCourse: number; }
@Injectable({providedIn: 'root'})
export class CourseService {
  private http = inject(HttpClient);
  private url = '/student/courses';
  list() { return this.http.get<Course[]>(this.url); }
  create(data: CourseInput) { return this.http.post<Course>(this.url, data); }
  update(id: number, data: CourseInput) { return this.http.put<Course>(`${this.url}/${id}`, data); }
  remove(id: number) { return this.http.delete<void>(`${this.url}/${id}`); }
}
