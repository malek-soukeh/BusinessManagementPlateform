import { Component, inject } from '@angular/core';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

import { PAYMENT_METHOD_LABELS } from '../../../core/models/payment.models';
import { Sale } from '../../../core/models/sale.models';
import { SaleService } from '../../../core/services/sale.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';

/** Asks why a sale is cancelled, then cancels it. Closes with the cancelled sale, or nothing. */
@Component({
  selector: 'app-cancel-sale-dialog',
  template: `
    <h2 mat-dialog-title>Annuler la vente</h2>
    <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
      <mat-dialog-content>
        <p>
          Vente <strong>{{ sale.invoiceNumber }}</strong> de <strong>{{ sale.totalAmount | number: '1.3-3' }} TND</strong>.
          Le stock sera rendu et la facture annulée. Cette action est définitive.
        </p>
        <p class="refund" *ngIf="sale.payments.length">
          À rembourser au client : <strong>{{ sale.totalAmount | number: '1.3-3' }} TND</strong> ({{ methodLabel }}).
        </p>
        <mat-form-field appearance="outline" class="full">
          <mat-label>Motif</mat-label>
          <input matInput formControlName="reason" maxlength="255" autocomplete="off" cdkFocusInitial />
          <mat-hint>Par exemple : erreur de produit, retour du client.</mat-hint>
          <mat-error>Le motif est obligatoire.</mat-error>
        </mat-form-field>
        <p class="form-error" role="alert" *ngIf="errorMessage">{{ errorMessage }}</p>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Retour</button>
        <button mat-flat-button color="warn" type="submit" [disabled]="saving">
          <mat-spinner *ngIf="saving" diameter="18"></mat-spinner>
          Annuler la vente
        </button>
      </mat-dialog-actions>
    </form>
  `,
  styles: [`
    p { margin: 0 0 16px; }
    .refund { padding: 10px 14px; border-radius: 8px; background: var(--app-warning-soft); }
    .full { width: 100%; }
    .form-error { margin: 12px 0 0; color: var(--app-danger); font-size: 14px; }
    button mat-spinner { display: inline-block; margin-right: 8px; }
  `]
})
export class CancelSaleDialogComponent {
  private readonly sales = inject(SaleService);
  private readonly dialogRef = inject<MatDialogRef<CancelSaleDialogComponent, Sale>>(MatDialogRef);
  readonly sale = inject<Sale>(MAT_DIALOG_DATA);

  readonly reason = new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.pattern(/\S/)] });
  readonly form = new FormGroup({ reason: this.reason });
  saving = false;
  errorMessage: string | null = null;

  get methodLabel(): string {
    return this.sale.payments.map(payment => PAYMENT_METHOD_LABELS[payment.method].toLowerCase()).join(' + ');
  }

  submit(): void {
    if (this.form.invalid || this.saving) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving = true;
    this.errorMessage = null;
    this.sales.cancel(this.sale.id, this.reason.value.trim()).subscribe({
      next: sale => this.dialogRef.close(sale),
      error: (error: unknown) => {
        this.saving = false;
        this.errorMessage = extractErrorMessage(error, 'La vente n\'a pas pu être annulée. Réessayez.');
      }
    });
  }
}
