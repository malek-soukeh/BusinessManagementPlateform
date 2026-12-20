import { Component, inject } from '@angular/core';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

import { Delivery } from '../../../core/models/delivery.models';
import { DeliveryService } from '../../../core/services/delivery.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';

/** Asks who received the goods, then marks the delivery done. Closes with the delivery, or nothing. */
@Component({
  selector: 'app-complete-delivery-dialog',
  template: `
    <h2 mat-dialog-title>Marquer livrée</h2>
    <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
      <mat-dialog-content>
        <p class="summary">Commande <strong>{{ delivery.orderNumber }}</strong> · {{ delivery.customerName }}</p>
        <mat-form-field appearance="outline" class="full">
          <mat-label>Reçue par</mat-label>
          <input matInput formControlName="recipient" maxlength="150" autocomplete="off" cdkFocusInitial />
          <mat-hint>Nom de la personne qui a reçu la marchandise.</mat-hint>
          <mat-error>Indiquez qui a reçu la marchandise.</mat-error>
        </mat-form-field>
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
    .form-error { margin: 12px 0 0; color: var(--app-danger); font-size: 14px; }
    button mat-spinner { display: inline-block; margin-right: 8px; }
  `]
})
export class CompleteDeliveryDialogComponent {
  private readonly deliveries = inject(DeliveryService);
  private readonly dialogRef = inject<MatDialogRef<CompleteDeliveryDialogComponent, Delivery>>(MatDialogRef);
  readonly delivery = inject<Delivery>(MAT_DIALOG_DATA);

  readonly recipient = new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.pattern(/\S/)] });
  /** Without a form group, the browser would submit the form itself and reload the page. */
  readonly form = new FormGroup({ recipient: this.recipient });
  saving = false;
  errorMessage: string | null = null;

  submit(): void {
    if (this.recipient.invalid || this.saving) {
      this.recipient.markAsTouched();
      return;
    }
    this.saving = true;
    this.errorMessage = null;
    this.deliveries.complete(this.delivery.id, this.recipient.value.trim()).subscribe({
      next: delivery => this.dialogRef.close(delivery),
      error: (error: unknown) => {
        this.saving = false;
        this.errorMessage = extractErrorMessage(error, 'La livraison n\'a pas pu être enregistrée. Réessayez.');
      }
    });
  }
}
