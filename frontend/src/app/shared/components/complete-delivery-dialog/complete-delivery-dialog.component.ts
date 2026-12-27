import { Component, inject } from '@angular/core';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { Observable } from 'rxjs';

import { PAYMENT_METHODS, PAYMENT_METHOD_LABELS, PaymentMethod } from '../../../core/models/payment.models';
import { extractErrorMessage } from '../../../core/utils/http-error.util';

export interface CompleteDeliveryData {
  orderNumber: string;
  customerName: string;
  /** What the customer pays, tax included; null when it is not known yet. */
  amountDue: number | null;
  /** Something is to collect: the payment questions are asked. */
  collect: boolean;
  /** The courier gives the name of who received the goods; a manager does not. */
  askRecipient: boolean;
  /** Records the delivery; the method is null when there is nothing to collect. */
  send: (recipientName: string | null, paymentMethod: PaymentMethod | null) => Observable<unknown>;
}

/** Marks an order delivered, with who received it and how the customer paid. Closes with true once recorded. */
@Component({
  selector: 'app-complete-delivery-dialog',
  template: `
    <h2 mat-dialog-title>Marquer livrée</h2>
    <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
      <mat-dialog-content>
        <p class="summary">Commande <strong>{{ data.orderNumber }}</strong> · {{ data.customerName }}</p>
        <mat-form-field appearance="outline" class="full" *ngIf="data.askRecipient">
          <mat-label>Reçue par</mat-label>
          <input matInput formControlName="recipient" maxlength="150" autocomplete="off" cdkFocusInitial />
          <mat-hint>Nom de la personne qui a reçu la marchandise.</mat-hint>
          <mat-error>Indiquez qui a reçu la marchandise.</mat-error>
        </mat-form-field>

        <section class="payment" *ngIf="data.collect" aria-label="Paiement">
          <p class="due" *ngIf="data.amountDue !== null">
            À encaisser <strong>{{ data.amountDue | number: '1.3-3' }} TND</strong>
          </p>
          <mat-form-field appearance="outline" class="full">
            <mat-label>Payé par</mat-label>
            <mat-select formControlName="method">
              <mat-option *ngFor="let method of methods" [value]="method">{{ methodLabels[method] }}</mat-option>
            </mat-select>
          </mat-form-field>
          <p class="hint">Le client paie la totalité à la livraison : la facture est réglée et part au client par e-mail.</p>
        </section>
        <p class="form-error" role="alert" *ngIf="errorMessage">{{ errorMessage }}</p>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Annuler</button>
        <button mat-flat-button color="primary" type="submit" [disabled]="saving">
          <mat-spinner *ngIf="saving" diameter="18"></mat-spinner>
          Marquer livrée
        </button>
      </mat-dialog-actions>
    </form>
  `,
  styles: [`
    .summary { margin: 0 0 16px; }
    .full { width: 100%; }
    .payment { margin-top: 8px; }
    .due {
      display: flex; justify-content: space-between; gap: 16px; margin: 0 0 16px; padding: 12px 16px;
      border-radius: 8px; background: var(--app-warning-soft); font-variant-numeric: tabular-nums;
    }
    .hint { margin: 4px 0 0; font-size: 12px; color: var(--app-muted); }
    .form-error { margin: 12px 0 0; color: var(--app-danger); font-size: 14px; }
    button mat-spinner { display: inline-block; margin-right: 8px; }
  `]
})
export class CompleteDeliveryDialogComponent {
  private readonly dialogRef = inject<MatDialogRef<CompleteDeliveryDialogComponent, boolean>>(MatDialogRef);
  readonly data = inject<CompleteDeliveryData>(MAT_DIALOG_DATA);

  readonly methods = PAYMENT_METHODS;
  readonly methodLabels = PAYMENT_METHOD_LABELS;
  readonly recipient = new FormControl('', {
    nonNullable: true,
    validators: this.data.askRecipient ? [Validators.required, Validators.pattern(/\S/)] : []
  });
  readonly method = new FormControl<PaymentMethod>('CASH', { nonNullable: true });
  /** Without a form group, the browser would submit the form itself and reload the page. */
  readonly form = new FormGroup({ recipient: this.recipient, method: this.method });
  saving = false;
  errorMessage: string | null = null;

  submit(): void {
    if (this.form.invalid || this.saving) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving = true;
    this.errorMessage = null;
    const paidWith = this.data.collect ? this.method.value : null;
    this.data.send(this.data.askRecipient ? this.recipient.value.trim() : null, paidWith).subscribe({
      next: () => this.dialogRef.close(true),
      error: (error: unknown) => {
        this.saving = false;
        this.errorMessage = extractErrorMessage(error, 'La livraison n\'a pas pu être enregistrée. Réessayez.');
      }
    });
  }
}
