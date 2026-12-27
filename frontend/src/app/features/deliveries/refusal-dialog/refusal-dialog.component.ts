import { Component, inject } from '@angular/core';
import { FormArray, FormControl, FormGroup, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

import { Delivery } from '../../../core/models/delivery.models';
import { DeliveryService } from '../../../core/services/delivery.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';
import { maxDecimals } from '../../../shared/validators';

/** The units the customer does not take at the door. Closes with the delivery, smaller, or nothing. */
@Component({
  selector: 'app-refusal-dialog',
  template: `
    <h2 mat-dialog-title>Refus partiel</h2>
    <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
      <mat-dialog-content>
        <p class="summary">Commande <strong>{{ delivery.orderNumber }}</strong> · {{ delivery.customerName }}</p>
        <p class="hint">Le client garde le reste : vous encaissez le nouveau montant, et rapportez les articles refusés.</p>
        <div class="line" *ngFor="let line of lines">
          <span class="name">{{ line.quantity }} × {{ line.name }}</span>
          <mat-form-field appearance="outline" class="refused" subscriptSizing="dynamic">
            <mat-label>Refusés</mat-label>
            <input matInput type="number" min="0" [max]="line.quantity" step="1" inputmode="numeric" [formControl]="line.refused" />
            <mat-error>De 0 à {{ line.quantity }}.</mat-error>
          </mat-form-field>
        </div>
        <mat-form-field appearance="outline" class="full reason">
          <mat-label>Motif</mat-label>
          <input matInput formControlName="reason" maxlength="255" autocomplete="off" />
          <mat-hint>Par exemple : carton abîmé, mauvais modèle.</mat-hint>
          <mat-error>Le motif est obligatoire.</mat-error>
        </mat-form-field>
        <p class="form-error" role="alert" *ngIf="errorMessage">{{ errorMessage }}</p>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Annuler</button>
        <button mat-flat-button color="primary" type="submit" [disabled]="saving">
          <mat-spinner *ngIf="saving" diameter="18"></mat-spinner>
          Enregistrer le refus
        </button>
      </mat-dialog-actions>
    </form>
  `,
  styles: [`
    .summary, .hint { margin: 0 0 12px; }
    .hint { font-size: 13px; color: var(--app-muted); }
    .full { width: 100%; }
    .line { display: flex; align-items: center; gap: 12px; padding: 8px 0; border-top: 1px solid var(--app-border); }
    .name { flex: 1 1 auto; min-width: 0; overflow-wrap: anywhere; }
    .refused { flex: 0 0 110px; }
    .reason { margin-top: 16px; }
    .form-error { margin: 12px 0 0; color: var(--app-danger); font-size: 14px; }
    button mat-spinner { display: inline-block; margin-right: 8px; }
  `]
})
export class RefusalDialogComponent {
  private readonly deliveries = inject(DeliveryService);
  private readonly dialogRef = inject<MatDialogRef<RefusalDialogComponent, Delivery>>(MatDialogRef);
  readonly delivery = inject<Delivery>(MAT_DIALOG_DATA);

  readonly lines = this.delivery.items
    .filter(item => item.orderItemId !== undefined)
    .map(item => ({
      id: item.orderItemId as number,
      name: item.productName,
      quantity: item.quantity,
      refused: new FormControl(0, {
        nonNullable: true,
        validators: [Validators.required, Validators.min(0), Validators.max(item.quantity), maxDecimals(0)]
      })
    }));
  readonly form = new FormGroup({
    refused: new FormArray(this.lines.map(line => line.refused)),
    reason: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.pattern(/\S/)] })
  });
  saving = false;
  errorMessage: string | null = null;

  submit(): void {
    if (this.form.invalid || this.saving) {
      this.form.markAllAsTouched();
      return;
    }
    const items = this.lines
      .filter(line => Number(line.refused.value) > 0)
      .map(line => ({ orderItemId: line.id, quantity: Number(line.refused.value) }));
    const ordered = this.lines.reduce((sum, line) => sum + line.quantity, 0);
    const refused = items.reduce((sum, item) => sum + item.quantity, 0);
    if (!items.length) {
      this.errorMessage = 'Indiquez au moins un article refusé.';
      return;
    }
    if (refused >= ordered) {
      this.errorMessage = 'Tout est refusé : signalez plutôt « Livraison impossible ».';
      return;
    }
    this.saving = true;
    this.errorMessage = null;
    this.deliveries.refuse(this.delivery.id, { reason: this.form.controls.reason.value.trim(), items }).subscribe({
      next: delivery => this.dialogRef.close(delivery),
      error: (error: unknown) => {
        this.saving = false;
        this.errorMessage = extractErrorMessage(error, 'Le refus n\'a pas pu être enregistré. Réessayez.');
      }
    });
  }
}
