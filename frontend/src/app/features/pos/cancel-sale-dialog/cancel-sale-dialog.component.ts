import { Component, OnInit, inject } from '@angular/core';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

import { PAYMENT_METHOD_LABELS } from '../../../core/models/payment.models';
import { Sale, SaleApprover } from '../../../core/models/sale.models';
import { AuthService } from '../../../core/services/auth.service';
import { SaleService } from '../../../core/services/sale.service';
import { apiErrorCode, extractErrorMessage } from '../../../core/utils/http-error.util';

/**
 * Asks why a sale is cancelled, then cancels it. A cashier also needs a manager, who picks his name and types his
 * PIN on the register (D54). Closes with the cancelled sale, or nothing.
 */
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

        <section class="approval" *ngIf="isCashier" aria-label="Accord du responsable">
          <p class="approval-title"><mat-icon aria-hidden="true">verified_user</mat-icon>Accord d'un responsable</p>
          <p class="muted" *ngIf="approvers === null">Chargement des responsables…</p>
          <p class="no-approver" role="alert" *ngIf="approvers?.length === 0">
            Aucun responsable n'a encore choisi de code PIN. Il le fait dans « Mon profil ».
          </p>
          <div class="approval-fields" *ngIf="approvers?.length">
            <mat-form-field appearance="outline">
              <mat-label>Responsable</mat-label>
              <mat-select formControlName="approverId">
                <mat-option *ngFor="let approver of approvers" [value]="approver.id">{{ approver.name }}</mat-option>
              </mat-select>
              <mat-error>Choisissez le responsable.</mat-error>
            </mat-form-field>
            <mat-form-field appearance="outline">
              <mat-label>Son code PIN</mat-label>
              <input
                matInput type="password" inputmode="numeric" maxlength="6" autocomplete="off"
                formControlName="approverPin" class="pin"
              />
              <mat-error *ngIf="pin.hasError('required')">Le responsable tape son code.</mat-error>
              <mat-error *ngIf="pin.hasError('pattern')">4 à 6 chiffres.</mat-error>
              <mat-error *ngIf="pin.hasError('incorrect')">Code PIN incorrect.</mat-error>
            </mat-form-field>
          </div>
        </section>

        <p class="form-error" role="alert" *ngIf="errorMessage">{{ errorMessage }}</p>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Retour</button>
        <button mat-flat-button color="warn" type="submit" [disabled]="saving || (isCashier && !approvers?.length)">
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
    .approval { margin-top: 8px; padding-top: 12px; border-top: 1px solid var(--app-border); }
    .approval-title { display: flex; align-items: center; gap: 8px; font-weight: 600; margin-bottom: 12px; }
    .approval-title mat-icon { color: var(--app-primary); }
    .approval-fields { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
    .no-approver { padding: 10px 14px; border-radius: 8px; background: var(--app-warning-soft); }
    .pin { letter-spacing: 0.3em; }
    .form-error { margin: 12px 0 0; color: var(--app-danger); font-size: 14px; }
    button mat-spinner { display: inline-block; margin-right: 8px; }
    @media (max-width: 480px) { .approval-fields { grid-template-columns: 1fr; } }
  `]
})
export class CancelSaleDialogComponent implements OnInit {
  private readonly sales = inject(SaleService);
  private readonly dialogRef = inject<MatDialogRef<CancelSaleDialogComponent, Sale>>(MatDialogRef);
  readonly sale = inject<Sale>(MAT_DIALOG_DATA);
  readonly isCashier = inject(AuthService).hasAnyRole(['CASHIER']);

  readonly reason = new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.pattern(/\S/)] });
  readonly approverId = new FormControl<number | null>(null, this.isCashier ? [Validators.required] : []);
  readonly pin = new FormControl('', {
    nonNullable: true, validators: this.isCashier ? [Validators.required, Validators.pattern(/^\d{4,6}$/)] : []
  });
  readonly form = new FormGroup({ reason: this.reason, approverId: this.approverId, approverPin: this.pin });
  /** Null while loading. */
  approvers: SaleApprover[] | null = null;
  saving = false;
  errorMessage: string | null = null;

  get methodLabel(): string {
    return this.sale.payments.map(payment => PAYMENT_METHOD_LABELS[payment.method].toLowerCase()).join(' + ');
  }

  ngOnInit(): void {
    if (!this.isCashier) {
      return;
    }
    this.sales.approvers().subscribe({
      next: approvers => {
        this.approvers = approvers;
        if (approvers.length === 1) {
          this.approverId.setValue(approvers[0].id);
        }
      },
      error: (error: unknown) => {
        this.approvers = [];
        this.errorMessage = extractErrorMessage(error, 'Impossible de charger les responsables.');
      }
    });
  }

  submit(): void {
    if (this.form.invalid || this.saving) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving = true;
    this.errorMessage = null;
    this.sales.cancel(this.sale.id, {
      reason: this.reason.value.trim(),
      approverId: this.isCashier ? this.approverId.value : null,
      approverPin: this.isCashier ? this.pin.value : null
    }).subscribe({
      next: sale => this.dialogRef.close(sale),
      error: (error: unknown) => {
        this.saving = false;
        if (apiErrorCode(error) === 'INVALID_POS_PIN') {
          this.pin.setValue('');
          this.pin.setErrors({ incorrect: true });
          this.pin.markAsTouched();
          return;
        }
        this.errorMessage = extractErrorMessage(error, 'La vente n\'a pas pu être annulée. Réessayez.');
      }
    });
  }
}
