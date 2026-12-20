import { Component, inject } from '@angular/core';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

import { PAYMENT_METHOD_LABELS, Payment } from '../../../core/models/payment.models';
import { PaymentService } from '../../../core/services/payment.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';

/** Asks why a payment is cancelled, then cancels it. Closes with the payment, or nothing. */
@Component({
  selector: 'app-cancel-payment-dialog',
  template: `
    <h2 mat-dialog-title>Annuler le paiement</h2>
    <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
      <mat-dialog-content>
        <p>
          Paiement de <strong>{{ payment.amount | number: '1.3-3' }} TND</strong> ({{ method }}) sur la facture
          {{ payment.invoiceNumber }}. Il restera visible mais ne comptera plus : la facture redevient à payer, et vous
          pourrez saisir le bon montant.
        </p>
        <mat-form-field appearance="outline" class="full">
          <mat-label>Motif</mat-label>
          <input matInput formControlName="reason" maxlength="255" autocomplete="off" cdkFocusInitial />
          <mat-hint>Par exemple : mauvais montant, mauvaise facture.</mat-hint>
          <mat-error>Le motif est obligatoire.</mat-error>
        </mat-form-field>
        <p class="form-error" role="alert" *ngIf="errorMessage">{{ errorMessage }}</p>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Retour</button>
        <button mat-flat-button color="warn" type="submit" [disabled]="saving">
          <mat-spinner *ngIf="saving" diameter="18"></mat-spinner>
          Annuler le paiement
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
export class CancelPaymentDialogComponent {
  private readonly payments = inject(PaymentService);
  private readonly dialogRef = inject<MatDialogRef<CancelPaymentDialogComponent, Payment>>(MatDialogRef);
  readonly payment = inject<Payment>(MAT_DIALOG_DATA);
  readonly method = PAYMENT_METHOD_LABELS[this.payment.method].toLowerCase();

  readonly reason = new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.pattern(/\S/)] });
  readonly form = new FormGroup({ reason: this.reason });
  saving = false;
  errorMessage: string | null = null;

  submit(): void {
    if (this.form.invalid || this.saving) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving = true;
    this.errorMessage = null;
    this.payments.cancel(this.payment.invoiceId, this.payment.id, this.reason.value.trim()).subscribe({
      next: payment => this.dialogRef.close(payment),
      error: (error: unknown) => {
        this.saving = false;
        this.errorMessage = extractErrorMessage(error, 'Le paiement n\'a pas pu être annulé. Réessayez.');
      }
    });
  }
}
