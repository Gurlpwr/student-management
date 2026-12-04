import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Department, DepartmentInput } from './department.model';
import { DepartmentService } from './department.service';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  templateUrl: './app.component.html',
})
export class AppComponent implements OnInit {
  private readonly formBuilder = inject(FormBuilder);
  private readonly departmentService = inject(DepartmentService);

  readonly departmentForm = this.formBuilder.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(100)]],
    location: ['', [Validators.required, Validators.maxLength(120)]],
    phone: ['', [Validators.required, Validators.maxLength(30)]],
    head: ['', [Validators.required, Validators.maxLength(100)]],
  });

  departments: Department[] = [];
  searchTerm = '';
  editingDepartmentId: number | null = null;
  loading = false;
  saving = false;
  errorMessage = '';
  successMessage = '';

  ngOnInit(): void {
    this.loadDepartments();
  }

  get filteredDepartments(): Department[] {
    const term = this.searchTerm.trim().toLocaleLowerCase();
    if (!term) {
      return this.departments;
    }

    return this.departments.filter((department) =>
      [department.name, department.location, department.phone, department.head]
        .some((value) => value?.toLocaleLowerCase().includes(term)),
    );
  }

  loadDepartments(): void {
    this.loading = true;
    this.errorMessage = '';

    this.departmentService.getAll().subscribe({
      next: (departments) => {
        this.departments = departments;
        this.loading = false;
      },
      error: (error: unknown) => {
        this.errorMessage = this.describeError(error, 'Impossible de charger les départements.');
        this.loading = false;
      },
    });
  }

  editDepartment(department: Department): void {
    this.editingDepartmentId = department.idDepartment;
    this.departmentForm.setValue({
      name: department.name ?? '',
      location: department.location ?? '',
      phone: department.phone ?? '',
      head: department.head ?? '',
    });
    this.errorMessage = '';
    this.successMessage = '';
  }

  cancelEdit(): void {
    this.editingDepartmentId = null;
    this.departmentForm.reset();
    this.errorMessage = '';
    this.successMessage = '';
  }

  saveDepartment(): void {
    if (this.departmentForm.invalid || this.saving) {
      this.departmentForm.markAllAsTouched();
      return;
    }

    const values: DepartmentInput = this.departmentForm.getRawValue();
    const editingId = this.editingDepartmentId;
    this.saving = true;
    this.errorMessage = '';
    this.successMessage = '';

    const request = editingId === null
      ? this.departmentService.create(values)
      : this.departmentService.update({ idDepartment: editingId, ...values });

    request.subscribe({
      next: () => {
        this.saving = false;
        this.successMessage = editingId === null
          ? 'Département créé avec succès.'
          : 'Département modifié avec succès.';
        this.editingDepartmentId = null;
        this.departmentForm.reset();
        this.loadDepartments();
      },
      error: (error: unknown) => {
        this.errorMessage = this.describeError(error, 'Échec de l’enregistrement du département.');
        this.saving = false;
      },
    });
  }

  deleteDepartment(department: Department): void {
    const confirmed = window.confirm(`Supprimer le département « ${department.name} » ?`);
    if (!confirmed) {
      return;
    }

    this.errorMessage = '';
    this.successMessage = '';
    this.departmentService.delete(department.idDepartment).subscribe({
      next: () => {
        this.departments = this.departments.filter(
          (item) => item.idDepartment !== department.idDepartment,
        );
        this.successMessage = 'Département supprimé.';
        if (this.editingDepartmentId === department.idDepartment) {
          this.cancelEdit();
        }
      },
      error: (error: unknown) => {
        this.errorMessage = this.describeError(error, 'Échec de la suppression du département.');
      },
    });
  }

  private describeError(error: unknown, fallback: string): string {
    if (!(error instanceof HttpErrorResponse)) {
      return fallback;
    }

    if (error.status === 0) {
      return 'API inaccessible. Vérifiez que Spring Boot fonctionne sur http://localhost:8089.';
    }

    const serverMessage = error.error?.message;
    if (typeof serverMessage === 'string' && serverMessage.trim()) {
      return serverMessage;
    }

    if (error.status === 404) {
      return 'Ressource introuvable. Vérifiez les routes de l’API Département.';
    }

    return `${fallback} (HTTP ${error.status})`;
  }
}
