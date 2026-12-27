import { Component, inject } from '@angular/core';
import { AbstractControl, FormBuilder, ValidationErrors, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

import { Invoice, todayIso } from '../../../core/models/invoice.models';
import {
  PAYMENT_METHODS, PAYMENT_METHOD_ICONS, PAYMENT_METHOD_LABELS, Payment, PaymentMethod
} from '../../../core/models/payment.models';
import { PaymentService } from '../../../core/services/payment.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';

export interface PaymentDialogData {
  invoice: Pick<Invoice, 'id' | 'invoiceNumber' | 'totalAmount' | 'issueDate'>;
  /** What is left to pay, in TND. */
  remaining: number;
}

/** The API refuses a payment date in the future. */
function notFuture(control: AbstractControl): ValidationErrors | null {
  const value = control.value as string;
  return value && value > todayIso() ? { future: true } : null;
}

/**
 * Records a payment on an invoice (ADMIN and MANAGER). Closes with the payment, or nothing when cancelled.
 * The payment always settles the invoice: the amount is what is left to pay.
 */
@Component({
  selector: 'app-payment-dialog',
  templateUrl: './payment-dialog.component.html',
  styleUrls: ['./payment-dialog.component.scss']
})
export class PaymentDialogComponent {
  private readonly fb = inject(FormBuilder);
  private readonly payments = inject(PaymentService);
  private readonly dialogRef = inject<MatDialogRef<PaymentDialogComponent, Payment>>(MatDialogRef);
  readonly data = inject<PaymentDialogData>(MAT_DIALOG_DATA);

  readonly methods = PAYMENT_METHODS;
  readonly today = todayIso();
  saving = false;
  errorMessage: string | null = null;

  readonly form = this.fb.group({
    method: this.fb.nonNullable.control<PaymentMethod>('BANK_TRANSFER'),
    paymentDate: this.fb.nonNullable.control(todayIso(), [
      Validators.required, notFuture, control => this.checkNotBeforeInvoice(control)
    ])
  });

  methodLabel(method: PaymentMethod): string {
    return PAYMENT_METHOD_LABELS[method];
  }

  methodIcon(method: PaymentMethod): string {
    return PAYMENT_METHOD_ICONS[method];
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const value = this.form.getRawValue();
    this.saving = true;
    this.errorMessage = null;
    this.payments.record(this.data.invoice.id, {
      amount: this.data.remaining,
      method: value.method,
      paymentDate: this.toInstant(value.paymentDate)
    }).subscribe({
      next: payment => this.dialogRef.close(payment),
      error: (error: unknown) => {
        this.saving = false;
        this.errorMessage = extractErrorMessage(error, 'Paiement impossible. Réessayez plus tard.');
      }
    });
  }

  cancel(): void {
    this.dialogRef.close();
  }

  /** The API refuses a payment made before the invoice (yyyy-MM-dd dates compare as text). */
  private checkNotBeforeInvoice(control: AbstractControl): ValidationErrors | null {
    const value = control.value as string;
    return value && value < this.data.invoice.issueDate ? { beforeInvoice: true } : null;
  }

  /**
   * Today is sent as null so that the API records the exact time. Another day is sent at noon local
   * time, which stays on that same day whatever the time zone of the server.
   */
  private toInstant(date: string): string | null {
    if (date === todayIso()) {
      return null;
    }
    const [year, month, day] = date.split('-').map(Number);
    return new Date(year, month - 1, day, 12).toISOString();
  }
}
