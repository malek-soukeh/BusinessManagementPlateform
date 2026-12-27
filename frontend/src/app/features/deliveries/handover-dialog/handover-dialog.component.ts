import { Component, inject } from '@angular/core';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

import { CourierCash } from '../../../core/models/courier-cash.models';
import { CourierCashService } from '../../../core/services/courier-cash.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';
import { maxDecimals } from '../../../shared/validators';

/** The manager counts what a courier gives him. Closes with true once recorded. */
@Component({
  selector: 'app-handover-dialog',
  template: `
    <h2 mat-dialog-title>Recevoir la remise</h2>
    <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
      <mat-dialog-content>
        <p class="summary">{{ cash.courierName }}</p>
        <dl class="expected">
          <div><dt>Espèces attendues</dt><dd>{{ cash.cashAmount | number: '1.3-3' }} TND</dd></div>
          <div *ngIf="cash.checkCount"><dt>Chèques à recevoir</dt><dd>{{ cash.checkCount }} · {{ cash.checkAmount | number: '1.3-3' }} TND</dd></div>
        </dl>
        <p class="hint" *ngIf="cash.cashAmount < 0">Le livreur a avancé de l'argent pour des remboursements : à lui rendre.</p>
        <mat-form-field appearance="outline" class="full">
          <mat-label>Espèces comptées (TND)</mat-label>
          <input matInput type="number" formControlName="received" min="0" step="0.001" inputmode="decimal" cdkFocusInitial />
          <mat-error>Indiquez les espèces comptées.</mat-error>
        </mat-form-field>
        <p class="difference" role="status" *ngIf="difference !== 0">
          Écart : {{ difference > 0 ? '+' : '' }}{{ difference | number: '1.3-3' }} TND
        </p>
        <mat-form-field appearance="outline" class="full">
          <mat-label>Note</mat-label>
          <input matInput formControlName="note" maxlength="500" autocomplete="off" />
          <mat-hint>Obligatoire en cas d'écart.</mat-hint>
          <mat-error>Expliquez l'écart.</mat-error>
        </mat-form-field>
        <p class="form-error" role="alert" *ngIf="errorMessage">{{ errorMessage }}</p>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Annuler</button>
        <button mat-flat-button color="primary" type="submit" [disabled]="saving">
          <mat-spinner *ngIf="saving" diameter="18"></mat-spinner>
          Recevoir la remise
        </button>
      </mat-dialog-actions>
    </form>
  `,
  styles: [`
    .summary { margin: 0 0 12px; font-weight: 600; }
    .expected {
      margin: 0 0 16px; padding: 12px 16px; border-radius: 8px; background: var(--app-hover);
      font-variant-numeric: tabular-nums;
      div { display: flex; justify-content: space-between; gap: 16px; }
      dd { margin: 0; font-weight: 600; }
    }
    .hint { margin: 0 0 12px; font-size: 13px; color: var(--app-muted); }
    .full { width: 100%; }
    .difference { margin: 0 0 12px; color: var(--app-danger); font-weight: 600; }
    .form-error { margin: 12px 0 0; color: var(--app-danger); font-size: 14px; }
    button mat-spinner { display: inline-block; margin-right: 8px; }
  `]
})
export class HandoverDialogComponent {
  private readonly service = inject(CourierCashService);
  private readonly dialogRef = inject<MatDialogRef<HandoverDialogComponent, boolean>>(MatDialogRef);
  readonly cash = inject<CourierCash>(MAT_DIALOG_DATA);

  readonly received = new FormControl<number | null>(Math.max(this.cash.cashAmount, 0),
    [Validators.required, Validators.min(0), maxDecimals(3)]);
  readonly note = new FormControl('', { nonNullable: true });
  readonly form = new FormGroup({ received: this.received, note: this.note });
  saving = false;
  errorMessage: string | null = null;

  /** Counted less expected, in TND. */
  get difference(): number {
    const received = this.received.value;
    if (received === null || this.received.invalid) {
      return 0;
    }
    return (Math.round(received * 1000) - Math.round(this.cash.cashAmount * 1000)) / 1000;
  }

  submit(): void {
    if (this.difference !== 0 && !this.note.value.trim()) {
      this.note.setErrors({ required: true });
    }
    if (this.form.invalid || this.saving) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving = true;
    this.errorMessage = null;
    this.service.handOver(this.cash.courierId, {
      expectedCash: this.cash.cashAmount,
      receivedCash: this.received.value as number,
      note: this.note.value.trim() || null
    }).subscribe({
      next: () => this.dialogRef.close(true),
      error: (error: unknown) => {
        this.saving = false;
        this.errorMessage = extractErrorMessage(error, 'La remise n\'a pas pu être enregistrée. Réessayez.');
      }
    });
  }
}
