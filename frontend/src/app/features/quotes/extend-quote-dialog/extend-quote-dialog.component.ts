import { Component, inject } from '@angular/core';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

import { todayIso } from '../../../core/models/invoice.models';
import { Quote } from '../../../core/models/quote.models';
import { QuoteService } from '../../../core/services/quote.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';

const DEFAULT_DAYS = 30;

/** Asks the new validity date of a quote. Closes with the quote, or nothing. */
@Component({
  selector: 'app-extend-quote-dialog',
  template: `
    <h2 mat-dialog-title>Prolonger le devis</h2>
    <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
      <mat-dialog-content>
        <p>Le devis <strong>{{ quote.quoteNumber }}</strong> garde les mêmes produits et les mêmes prix.</p>
        <mat-form-field appearance="outline" class="full">
          <mat-label>Valable jusqu'au</mat-label>
          <input matInput type="date" formControlName="validUntil" [min]="today" />
          <mat-error>Choisissez une date à partir d'aujourd'hui.</mat-error>
        </mat-form-field>
        <p class="form-error" role="alert" *ngIf="errorMessage">{{ errorMessage }}</p>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Retour</button>
        <button mat-flat-button color="primary" type="submit" [disabled]="saving">
          <mat-spinner *ngIf="saving" diameter="18"></mat-spinner>
          Prolonger
        </button>
      </mat-dialog-actions>
    </form>
  `,
  styles: [`
    p { margin: 0 0 16px; }
    .full { width: 100%; }
    .form-error { margin: 12px 0 0; color: var(--app-danger); font-size: 14px; }
    button mat-spinner { display: inline-block; margin-right: 8px; }
  `]
})
export class ExtendQuoteDialogComponent {
  private readonly quotes = inject(QuoteService);
  private readonly dialogRef = inject<MatDialogRef<ExtendQuoteDialogComponent, Quote>>(MatDialogRef);
  readonly quote = inject<Quote>(MAT_DIALOG_DATA);

  readonly today = todayIso();
  readonly validUntil = new FormControl(this.inDays(DEFAULT_DAYS), {
    nonNullable: true,
    validators: [Validators.required, control => (control.value && control.value < this.today ? { past: true } : null)]
  });
  readonly form = new FormGroup({ validUntil: this.validUntil });
  saving = false;
  errorMessage: string | null = null;

  submit(): void {
    if (this.form.invalid || this.saving) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving = true;
    this.errorMessage = null;
    this.quotes.extend(this.quote.id, this.validUntil.value).subscribe({
      next: quote => this.dialogRef.close(quote),
      error: (error: unknown) => {
        this.saving = false;
        this.errorMessage = extractErrorMessage(error, 'Le devis n\'a pas pu être prolongé. Réessayez.');
      }
    });
  }

  private inDays(days: number): string {
    const date = new Date();
    date.setDate(date.getDate() + days);
    return todayIso(date);
  }
}
