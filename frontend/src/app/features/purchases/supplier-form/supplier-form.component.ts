import { Component, OnInit, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, Router } from '@angular/router';

import { SupplierPayload } from '../../../core/models/purchase.models';
import { SupplierService } from '../../../core/services/supplier.service';
import { apiErrorCode, extractErrorMessage } from '../../../core/utils/http-error.util';

@Component({
  selector: 'app-supplier-form',
  templateUrl: './supplier-form.component.html'
})
export class SupplierFormComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly suppliers = inject(SupplierService);
  private readonly snackBar = inject(MatSnackBar);

  supplierId: number | null = null;
  loading = false;
  saving = false;
  loadError: string | null = null;
  errorMessage: string | null = null;

  readonly form = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(150)]],
    contactName: ['', [Validators.maxLength(150)]],
    email: ['', [Validators.email, Validators.maxLength(255)]],
    phone: ['', [Validators.maxLength(20)]],
    address: ['', [Validators.maxLength(255)]],
    taxNumber: ['', [Validators.maxLength(50)]],
    notes: ['', [Validators.maxLength(1000)]]
  });

  get isEdit(): boolean {
    return this.supplierId !== null;
  }

  ngOnInit(): void {
    const id = this.route.snapshot.paramMap.get('id');
    if (id === null) {
      return;
    }
    this.supplierId = Number(id);
    this.loading = true;
    this.suppliers.get(this.supplierId).subscribe({
      next: supplier => {
        this.loading = false;
        this.form.setValue({
          name: supplier.name, contactName: supplier.contactName ?? '', email: supplier.email ?? '',
          phone: supplier.phone ?? '', address: supplier.address ?? '', taxNumber: supplier.taxNumber ?? '',
          notes: supplier.notes ?? ''
        });
      },
      error: (error: unknown) => {
        this.loading = false;
        this.loadError = extractErrorMessage(error, 'Fournisseur introuvable.');
      }
    });
  }

  submit(): void {
    if (this.form.invalid || this.saving) {
      this.form.markAllAsTouched();
      return;
    }
    const value = this.form.getRawValue();
    const optional = (text: string) => text.trim() || null;
    const payload: SupplierPayload = {
      name: value.name.trim(), contactName: optional(value.contactName), email: optional(value.email),
      phone: optional(value.phone), address: optional(value.address), taxNumber: optional(value.taxNumber),
      notes: optional(value.notes)
    };
    this.saving = true;
    this.errorMessage = null;
    const request$ = this.supplierId === null ? this.suppliers.create(payload) : this.suppliers.update(this.supplierId, payload);
    request$.subscribe({
      next: () => {
        this.saving = false;
        this.snackBar.open(this.isEdit ? 'Fournisseur enregistré.' : 'Fournisseur créé.', 'OK', { duration: 4000 });
        void this.router.navigate(['/suppliers']);
      },
      error: (error: unknown) => {
        this.saving = false;
        if (apiErrorCode(error) === 'TAX_NUMBER_ALREADY_USED') {
          this.form.controls.taxNumber.setErrors({ taken: true });
          this.form.controls.taxNumber.markAsTouched();
          return;
        }
        this.errorMessage = extractErrorMessage(error, 'Enregistrement impossible. Réessayez plus tard.');
      }
    });
  }
}
