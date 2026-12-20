import { Component, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { Observable } from 'rxjs';

import { DELIVERY_FAILURE_LABELS, DeliveryFailureReason } from '../../../core/models/delivery.models';
import { extractErrorMessage } from '../../../core/utils/http-error.util';

export interface FailDeliveryData {
  orderNumber: string;
  customerName: string;
  hint: string;
  /** The call that records the failure: not the same for a courier and for a manager. */
  send: (reason: DeliveryFailureReason, note: string | null) => Observable<unknown>;
}

/** Asks why the goods could not be delivered. Closes with true once recorded. */
@Component({
  selector: 'app-fail-delivery-dialog',
  template: `
    <h2 mat-dialog-title>Livraison impossible</h2>
    <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
      <mat-dialog-content>
        <p class="summary">Commande <strong>{{ data.orderNumber }}</strong> · {{ data.customerName }}</p>
        <div class="reasons" role="group" aria-label="Raison">
          <button
            *ngFor="let reason of reasons" mat-stroked-button type="button" class="reason"
            [class.active]="form.value.reason === reason" [attr.aria-pressed]="form.value.reason === reason"
            (click)="form.controls.reason.setValue(reason)"
          >{{ labels[reason] }}</button>
        </div>
        <mat-form-field appearance="outline" class="full">
          <mat-label>Précision (facultatif)</mat-label>
          <textarea matInput rows="2" formControlName="note" maxlength="500"></textarea>
        </mat-form-field>
        <p class="hint">{{ data.hint }}</p>
        <p class="form-error" role="alert" *ngIf="errorMessage">{{ errorMessage }}</p>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Retour</button>
        <button mat-flat-button color="warn" type="submit" [disabled]="saving">
          <mat-spinner *ngIf="saving" diameter="18"></mat-spinner>
          Signaler l'échec
        </button>
      </mat-dialog-actions>
    </form>
  `,
  styles: [`
    .summary { margin: 0 0 12px; }
    .reasons { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; margin-bottom: 16px; }
    .reason { height: 48px; white-space: normal; line-height: 1.2; }
    .reason.active { background: var(--app-primary); color: var(--app-on-primary); }
    .full { width: 100%; }
    .hint { margin: 0; font-size: 13px; color: var(--app-muted); }
    .form-error { margin: 12px 0 0; color: var(--app-danger); font-size: 14px; }
    button mat-spinner { display: inline-block; margin-right: 8px; }
  `]
})
export class FailDeliveryDialogComponent {
  private readonly dialogRef = inject<MatDialogRef<FailDeliveryDialogComponent, boolean>>(MatDialogRef);
  private readonly fb = inject(FormBuilder);
  readonly data = inject<FailDeliveryData>(MAT_DIALOG_DATA);

  readonly labels = DELIVERY_FAILURE_LABELS;
  readonly reasons = Object.keys(DELIVERY_FAILURE_LABELS) as DeliveryFailureReason[];
  readonly form = this.fb.group({
    reason: this.fb.control<DeliveryFailureReason | null>(null, Validators.required),
    note: this.fb.nonNullable.control('')
  });
  saving = false;
  errorMessage: string | null = null;

  submit(): void {
    const { reason, note } = this.form.getRawValue();
    if (reason === null) {
      this.errorMessage = 'Choisissez une raison.';
      return;
    }
    if (this.saving) {
      return;
    }
    this.saving = true;
    this.errorMessage = null;
    this.data.send(reason, note.trim() || null).subscribe({
      next: () => this.dialogRef.close(true),
      error: (error: unknown) => {
        this.saving = false;
        this.errorMessage = extractErrorMessage(error, 'L\'échec n\'a pas pu être enregistré. Réessayez.');
      }
    });
  }
}
