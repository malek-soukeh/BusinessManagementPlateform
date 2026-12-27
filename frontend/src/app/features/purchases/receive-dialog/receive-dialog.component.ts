import { Component, inject } from '@angular/core';
import { FormArray, FormControl, FormGroup, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

import { PurchaseOrder, PurchaseOrderItem } from '../../../core/models/purchase.models';
import { PurchaseOrderService } from '../../../core/services/purchase-order.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';
import { integer } from '../../../shared/validators';

/** What arrived from the supplier, line by line; everything left is proposed. Closes with the order updated. */
@Component({
  selector: 'app-receive-dialog',
  template: `
    <h2 mat-dialog-title>Réceptionner {{ order.orderNumber }}</h2>
    <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
      <mat-dialog-content>
        <p class="intro">Saisissez ce qui est arrivé. Le stock monte et le prix d'achat devient le coût moyen pondéré.</p>
        <div formArrayName="quantities" class="lines">
          <div class="line" *ngFor="let item of open; let i = index">
            <div class="line-text">
              <span class="name">{{ item.productName }}</span>
              <span class="detail">{{ item.productReference }} · reste {{ item.quantity - item.receivedQuantity | number }} sur {{ item.quantity | number }}</span>
            </div>
            <mat-form-field appearance="outline" class="quantity" subscriptSizing="dynamic">
              <mat-label>Reçu</mat-label>
              <input matInput type="number" min="0" [max]="item.quantity - item.receivedQuantity" [formControlName]="i" />
              <mat-error>De 0 à {{ item.quantity - item.receivedQuantity | number }}.</mat-error>
            </mat-form-field>
          </div>
        </div>
        <mat-form-field appearance="outline" class="full">
          <mat-label>Remarque</mat-label>
          <input matInput formControlName="note" placeholder="N° du bon de livraison, état…" autocomplete="off" />
        </mat-form-field>
        <p class="form-error" role="alert" *ngIf="errorMessage">{{ errorMessage }}</p>
      </mat-dialog-content>
      <mat-dialog-actions>
        <button mat-button type="button" id="receive-none" (click)="setAll(false)">Tout à 0</button>
        <button mat-button type="button" id="receive-all" (click)="setAll(true)">Tout le reste</button>
        <span class="spacer"></span>
        <button mat-button type="button" mat-dialog-close>Annuler</button>
        <button mat-flat-button color="primary" type="submit" id="confirm-reception" [disabled]="saving || nothing">Enregistrer la réception</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: [`
    .intro { margin: 0 0 12px; color: var(--app-muted); font-size: 14px; }
    .line { display: flex; align-items: center; gap: 16px; padding: 8px 0; border-top: 1px solid var(--app-border); }
    .line:first-child { border-top: none; }
    .line-text { display: flex; flex: 1 1 auto; flex-direction: column; min-width: 0; }
    .name { font-weight: 500; }
    .detail { font-size: 12px; color: var(--app-muted); }
    .quantity { width: 110px; }
    .full { width: 100%; margin-top: 12px; }
    .form-error { color: var(--app-danger); font-size: 14px; }
    .spacer { flex: 1 1 auto; }
  `]
})
export class ReceiveDialogComponent {
  private readonly purchases = inject(PurchaseOrderService);
  private readonly dialogRef = inject<MatDialogRef<ReceiveDialogComponent, PurchaseOrder>>(MatDialogRef);
  readonly order = inject<PurchaseOrder>(MAT_DIALOG_DATA);

  /** The lines still waiting for goods. */
  readonly open: PurchaseOrderItem[] = this.order.items.filter(item => item.receivedQuantity < item.quantity);
  readonly form = new FormGroup({
    quantities: new FormArray(this.open.map(item => new FormControl<number | null>(item.quantity - item.receivedQuantity,
      [Validators.required, Validators.min(0), Validators.max(item.quantity - item.receivedQuantity), integer]))),
    note: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(200)] })
  });

  saving = false;
  errorMessage: string | null = null;

  get nothing(): boolean {
    return this.form.controls.quantities.controls.every(control => !Number(control.value));
  }

  setAll(everything: boolean): void {
    this.form.controls.quantities.controls.forEach((control, i) =>
      control.setValue(everything ? this.open[i].quantity - this.open[i].receivedQuantity : 0));
  }

  submit(): void {
    if (this.form.invalid || this.nothing || this.saving) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving = true;
    this.errorMessage = null;
    const quantities = this.form.controls.quantities.getRawValue();
    this.purchases.receive(this.order.id, {
      items: this.open.map((item, i) => ({ itemId: item.id, quantity: Number(quantities[i]) })).filter(item => item.quantity > 0),
      note: this.form.controls.note.value.trim() || null
    }).subscribe({
      next: order => this.dialogRef.close(order),
      error: (error: unknown) => {
        this.saving = false;
        this.errorMessage = extractErrorMessage(error, 'La réception n\'a pas pu être enregistrée. Réessayez.');
      }
    });
  }
}
