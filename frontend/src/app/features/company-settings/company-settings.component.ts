import { Component, OnInit, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { MatSnackBar } from '@angular/material/snack-bar';

import { CompanySettings, CompanySettingsPayload } from '../../core/models/company-settings.models';
import { CompanySettingsService } from '../../core/services/company-settings.service';
import { extractErrorMessage } from '../../core/utils/http-error.util';

/** The seller of the documents: saved in the database, used from the next document on. */
@Component({
  selector: 'app-company-settings',
  templateUrl: './company-settings.component.html',
  styleUrls: ['./company-settings.component.scss']
})
export class CompanySettingsComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly settings = inject(CompanySettingsService);
  private readonly snackBar = inject(MatSnackBar);

  loading = true;
  saving = false;
  loadError: string | null = null;
  errorMessage: string | null = null;
  updatedAt: string | null = null;

  readonly form = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(150)]],
    taxNumber: ['', [Validators.maxLength(50)]],
    address: ['', [Validators.maxLength(255)]],
    phone: ['', [Validators.maxLength(20)]],
    email: ['', [Validators.email, Validators.maxLength(255)]],
    bankAccount: ['', [Validators.maxLength(50)]]
  });

  ngOnInit(): void {
    this.settings.get().subscribe({
      next: settings => {
        this.loading = false;
        this.show(settings);
      },
      error: (error: unknown) => {
        this.loading = false;
        this.loadError = extractErrorMessage(error, 'Impossible de charger les paramètres. Réessayez plus tard.');
      }
    });
  }

  /** What the top of the documents will show, as typed. */
  get preview(): { name: string; lines: string[] } {
    const value = this.form.getRawValue();
    const lines = [
      value.address.trim(),
      value.taxNumber.trim() ? `Matricule fiscal : ${value.taxNumber.trim()}` : '',
      value.phone.trim() ? `Tél. : ${value.phone.trim()}` : '',
      value.email.trim()
    ].filter(line => line !== '');
    return { name: value.name.trim(), lines };
  }

  submit(): void {
    if (this.form.invalid || this.saving) {
      this.form.markAllAsTouched();
      return;
    }
    const value = this.form.getRawValue();
    const optional = (text: string) => text.trim() || null;
    const payload: CompanySettingsPayload = {
      name: value.name.trim(), address: optional(value.address), taxNumber: optional(value.taxNumber),
      phone: optional(value.phone), email: optional(value.email), bankAccount: optional(value.bankAccount)
    };
    this.saving = true;
    this.errorMessage = null;
    this.settings.update(payload).subscribe({
      next: settings => {
        this.saving = false;
        this.show(settings);
        this.snackBar.open('Paramètres enregistrés : ils figurent sur les prochains documents.', 'OK', { duration: 4000 });
      },
      error: (error: unknown) => {
        this.saving = false;
        this.errorMessage = extractErrorMessage(error, 'Enregistrement impossible. Réessayez plus tard.');
      }
    });
  }

  private show(settings: CompanySettings): void {
    this.updatedAt = settings.updatedAt;
    this.form.setValue({
      name: settings.name ?? '', taxNumber: settings.taxNumber ?? '', address: settings.address ?? '',
      phone: settings.phone ?? '', email: settings.email ?? '', bankAccount: settings.bankAccount ?? ''
    });
    this.form.markAsPristine();
  }
}
