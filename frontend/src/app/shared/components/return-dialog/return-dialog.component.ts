import { Component, inject } from '@angular/core';
import { FormBuilder, FormControl, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { Observable } from 'rxjs';

import { CreditNote, CreditNotePayload, Invoice, returnAmounts } from '../../../core/models/invoice.models';
import { OrderItem } from '../../../core/models/order.models';
import { PAYMENT_METHODS, PAYMENT_METHOD_LABELS, PaymentMethod } from '../../../core/models/payment.models';
import { extractErrorMessage } from '../../../core/utils/http-error.util';
import { maxDecimals } from '../../validators';

export interface ReturnDialogData {
  invoice: Invoice;
  /** Creates the credit note: from the invoice, or by the courier from his delivery. */
  send: (payload: CreditNotePayload) => Observable<CreditNote>;
}

/**
 * What the customer brings back: the quantities, the reason, whether the goods go back to the stock, and how he
 * is refunded when he had already paid. Closes with the credit note, or nothing.
 */
@Component({
  selector: 'app-return-dialog',
  templateUrl: './return-dialog.component.html',
  styleUrls: ['./return-dialog.component.scss']
})
export class ReturnDialogComponent {
  private readonly dialogRef = inject<MatDialogRef<ReturnDialogComponent, CreditNote>>(MatDialogRef);
  private readonly fb = inject(FormBuilder);
  private readonly data = inject<ReturnDialogData>(MAT_DIALOG_DATA);
  readonly invoice = this.data.invoice;

  readonly methods = PAYMENT_METHODS;
  readonly methodLabels = PAYMENT_METHOD_LABELS;
  /** The lines with something left to return. */
  readonly lines = this.invoice.items
    .filter(item => this.left(item) > 0)
    .map(item => ({
      item,
      left: this.left(item),
      quantity: new FormControl(0, {
        nonNullable: true,
        validators: [Validators.required, Validators.min(0), Validators.max(this.left(item)), maxDecimals(0)]
      })
    }));
  readonly form = this.fb.group({
    quantities: this.fb.array(this.lines.map(line => line.quantity)),
    reason: this.fb.nonNullable.control('', [Validators.required, Validators.pattern(/\S/)]),
    restock: this.fb.nonNullable.control(true),
    refundMethod: this.fb.control<PaymentMethod | null>(null)
  });
  saving = false;
  errorMessage: string | null = null;

  get amounts(): { credit: number; refund: number } {
    return returnAmounts(this.invoice, Object.fromEntries(
      this.lines.map(line => [line.item.id, line.quantity.valid ? Number(line.quantity.value) : 0])));
  }

  get hasQuantity(): boolean {
    return this.lines.some(line => Number(line.quantity.value) > 0);
  }

  returnAll(): void {
    this.lines.forEach(line => line.quantity.setValue(line.left));
  }

  submit(): void {
    if (this.form.invalid || this.saving) {
      this.form.markAllAsTouched();
      return;
    }
    const { reason, restock, refundMethod } = this.form.getRawValue();
    const refund = this.amounts.refund > 0;
    if (!this.hasQuantity) {
      this.errorMessage = 'Indiquez la quantité rendue d\'au moins un produit.';
      return;
    }
    if (refund && refundMethod === null) {
      this.errorMessage = 'Choisissez comment le client est remboursé.';
      return;
    }
    this.saving = true;
    this.errorMessage = null;
    this.data.send({
      reason: reason.trim(),
      restock,
      refundMethod: refund ? refundMethod : null,
      items: this.lines
        .filter(line => Number(line.quantity.value) > 0)
        .map(line => ({ orderItemId: line.item.id, quantity: Number(line.quantity.value) }))
    }).subscribe({
      next: note => this.dialogRef.close(note),
      error: (error: unknown) => {
        this.saving = false;
        this.errorMessage = extractErrorMessage(error, 'Le retour n\'a pas pu être enregistré. Réessayez.');
      }
    });
  }

  private left(item: OrderItem): number {
    return item.quantity - (item.returnedQuantity ?? 0);
  }
}
