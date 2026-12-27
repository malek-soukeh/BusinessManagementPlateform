import { Component, inject } from '@angular/core';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

import { discountedPrice } from '../../../core/models/sale.models';
import { maxDecimals } from '../../../shared/validators';

export interface LineEditorData {
  title: string;
  /** Price before the discount, with tax; for the ticket, its total before the discount. */
  price: number;
  /** null for the whole ticket: only its discount changes. */
  quantity: number | null;
  maxQuantity: number;
  discountRate: number;
  /** The highest discount the connected user may give. */
  maxDiscount: number;
}

export type LineEditorResult = { quantity: number | null; discountRate: number } | 'remove';

/** Quantity and discount of a line, or the discount of the whole ticket, with big buttons for a touch screen. */
@Component({
  selector: 'app-line-editor-dialog',
  template: `
    <h2 mat-dialog-title>{{ data.title }}</h2>
    <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
      <mat-dialog-content>
        <section class="block" *ngIf="data.quantity !== null" aria-label="Quantité">
          <span class="label">Quantité</span>
          <div class="stepper">
            <button mat-stroked-button type="button" class="less" aria-label="Un de moins"
              [disabled]="(quantity.value ?? 1) <= 1" (click)="step(-1)"><mat-icon>remove</mat-icon></button>
            <input type="number" inputmode="numeric" min="1" [max]="data.maxQuantity" formControlName="quantity"
              aria-label="Quantité" />
            <button mat-stroked-button type="button" class="more" aria-label="Un de plus"
              [disabled]="(quantity.value ?? 0) >= data.maxQuantity" (click)="step(1)"><mat-icon>add</mat-icon></button>
          </div>
          <span class="hint">{{ data.maxQuantity | number }} en stock</span>
        </section>

        <section class="block" aria-label="Remise">
          <span class="label">Remise</span>
          <div class="rates" role="group" aria-label="Remises rapides">
            <button *ngFor="let rate of rates" mat-stroked-button type="button" class="rate"
              [class.active]="discount.value === rate" [attr.aria-pressed]="discount.value === rate"
              (click)="discount.setValue(rate)">{{ rate === 0 ? 'Aucune' : rate + ' %' }}</button>
          </div>
          <mat-form-field appearance="outline" class="full">
            <mat-label>Remise (%)</mat-label>
            <input matInput type="number" inputmode="decimal" min="0" [max]="data.maxDiscount" step="0.5" formControlName="discount" />
            <mat-hint>Au plus {{ data.maxDiscount | number: '1.0-2' }} %.</mat-hint>
            <mat-error>De 0 à {{ data.maxDiscount | number: '1.0-2' }} %, 2 décimales au plus.</mat-error>
          </mat-form-field>
          <p class="preview" *ngIf="discount.valid && discount.value">
            <span class="before">{{ data.price | number: '1.3-3' }}</span>
            <strong>{{ after | number: '1.3-3' }} TND</strong>
          </p>
        </section>
      </mat-dialog-content>
      <mat-dialog-actions>
        <button mat-button type="button" color="warn" class="remove" *ngIf="data.quantity !== null" (click)="remove()">
          <mat-icon>delete</mat-icon>Retirer
        </button>
        <span class="spacer"></span>
        <button mat-button type="button" mat-dialog-close>Annuler</button>
        <button mat-flat-button color="primary" type="submit">Appliquer</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: [`
    .block { display: grid; gap: 8px; margin-bottom: 20px; }
    .label { font-weight: 600; }
    .hint { font-size: 12px; color: var(--app-muted); }
    .stepper { display: flex; align-items: center; gap: 8px; }
    .stepper button { min-width: 56px; height: 56px; }
    .stepper input {
      width: 96px; height: 56px; border: 1px solid var(--app-border); border-radius: 8px; background: var(--app-surface);
      color: var(--app-text); font: inherit; font-size: 22px; text-align: center; font-variant-numeric: tabular-nums;
    }
    .rates { display: flex; flex-wrap: wrap; gap: 8px; }
    .rate { min-width: 72px; height: 48px; }
    .rate.active { border-color: var(--app-primary); background: var(--app-primary-soft); color: var(--app-primary); }
    .full { width: 100%; }
    .preview { display: flex; align-items: baseline; gap: 12px; margin: 0; font-variant-numeric: tabular-nums; }
    .before { color: var(--app-muted); text-decoration: line-through; }
    .spacer { flex: 1 1 auto; }
  `]
})
export class LineEditorDialogComponent {
  private readonly dialogRef = inject<MatDialogRef<LineEditorDialogComponent, LineEditorResult>>(MatDialogRef);
  readonly data = inject<LineEditorData>(MAT_DIALOG_DATA);

  /** The usual rates, those the user may give. */
  readonly rates = [0, 5, 10, 15, 20].filter(rate => rate <= this.data.maxDiscount);
  readonly quantity = new FormControl<number | null>(this.data.quantity ?? 1,
    [Validators.required, Validators.min(1), Validators.max(this.data.maxQuantity), maxDecimals(0)]);
  readonly discount = new FormControl<number | null>(this.data.discountRate,
    [Validators.min(0), Validators.max(this.data.maxDiscount), maxDecimals(2)]);
  readonly form = new FormGroup({ quantity: this.quantity, discount: this.discount });

  get after(): number {
    return discountedPrice(this.data.price, this.discount.value);
  }

  step(delta: number): void {
    this.quantity.setValue(Math.max(1, Math.min((this.quantity.value ?? 1) + delta, this.data.maxQuantity)));
  }

  remove(): void {
    this.dialogRef.close('remove');
  }

  submit(): void {
    if (this.data.quantity === null) {
      this.quantity.disable();
    }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.dialogRef.close({
      quantity: this.data.quantity === null ? null : Number(this.quantity.value),
      discountRate: Number(this.discount.value) || 0
    });
  }
}
