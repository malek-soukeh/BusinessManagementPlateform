import { Component, HostListener, inject } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

import { PAYMENT_METHOD_ICONS, PAYMENT_METHOD_LABELS, PaymentMethod, toMillimes } from '../../../core/models/payment.models';
import { MAX_TENDERS, SALE_METHODS, SaleTender } from '../../../core/models/sale.models';

export interface TenderData {
  total: number;
}

const KEYS = ['7', '8', '9', '4', '5', '6', '1', '2', '3', ',', '0', 'back'];

/**
 * Takes the payment of a sale: one way, or up to three that add up to the total (paid at once, in full).
 * Closes with the parts, or nothing when cancelled.
 */
@Component({
  selector: 'app-tender-dialog',
  template: `
    <div class="head">
      <h2 mat-dialog-title>Encaisser</h2>
      <strong class="total">{{ data.total | number: '1.3-3' }} TND</strong>
    </div>
    <mat-dialog-content>
      <ul class="parts" *ngIf="parts.length" aria-label="Paiements déjà saisis">
        <li *ngFor="let part of parts; let i = index">
          <mat-icon aria-hidden="true">{{ icons[part.method] }}</mat-icon>
          <span>{{ labels[part.method] }}</span>
          <strong>{{ part.amount | number: '1.3-3' }}</strong>
          <button mat-icon-button type="button" class="drop" [attr.aria-label]="'Retirer ' + labels[part.method]"
            (click)="drop(i)"><mat-icon>close</mat-icon></button>
        </li>
      </ul>

      <div class="methods" role="group" aria-label="Mode de paiement">
        <button *ngFor="let option of methods" mat-stroked-button type="button" class="method" [id]="'tender-' + option"
          [class.active]="method === option" [attr.aria-pressed]="method === option"
          [disabled]="option === 'CASH' && cashUsed" (click)="pick(option)">
          <mat-icon>{{ icons[option] }}</mat-icon>{{ option === 'CARD' ? 'Carte' : labels[option] }}
        </button>
      </div>

      <div class="screen" aria-live="polite">
        <span class="screen-label">{{ method === 'CASH' ? 'Reçu' : 'Montant' }}</span>
        <span class="screen-value">{{ entry || (remaining | number: '1.3-3') }}</span>
      </div>
      <p class="status" role="status" [class.warn]="tooMuch">
        <ng-container *ngIf="tooMuch; else fine">Au plus {{ remaining | number: '1.3-3' }} TND par {{ labels[method] | lowercase }}.</ng-container>
        <ng-template #fine>
          <span *ngIf="change > 0">Monnaie à rendre <strong class="change">{{ change | number: '1.3-3' }} TND</strong></span>
          <span *ngIf="change === 0 && left > 0">Reste ensuite <strong>{{ left | number: '1.3-3' }} TND</strong></span>
          <span *ngIf="change === 0 && left === 0">Reste à payer <strong>{{ remaining | number: '1.3-3' }} TND</strong></span>
        </ng-template>
      </p>

      <div class="quick" role="group" aria-label="Montants rapides">
        <button *ngFor="let amount of quickAmounts" mat-stroked-button type="button" class="quick-amount" (click)="setAmount(amount)">
          {{ amount | number: '1.0-3' }}
        </button>
      </div>

      <div class="keypad" role="group" aria-label="Clavier">
        <button *ngFor="let key of keys" mat-stroked-button type="button" class="key" [attr.aria-label]="key === 'back' ? 'Effacer' : key"
          (click)="press(key)">
          <mat-icon *ngIf="key === 'back'; else digit">backspace</mat-icon>
          <ng-template #digit>{{ key }}</ng-template>
        </button>
      </div>
    </mat-dialog-content>
    <mat-dialog-actions>
      <button mat-stroked-button type="button" id="add-tender" [disabled]="!canSplit" (click)="split()">
        <mat-icon>call_split</mat-icon>Autre mode
      </button>
      <span class="spacer"></span>
      <button mat-button type="button" mat-dialog-close>Annuler</button>
      <button mat-flat-button color="primary" type="button" id="confirm-tender" [disabled]="!canConfirm" (click)="confirm()">
        Valider
      </button>
    </mat-dialog-actions>
  `,
  styles: [`
    /* The keypad stays whole on a till screen. */
    mat-dialog-content { max-height: 82vh; }
    .head { display: flex; align-items: baseline; justify-content: space-between; gap: 16px; padding-right: 24px; }
    .total { font-size: 24px; font-variant-numeric: tabular-nums; }
    .parts { margin: 0 0 12px; padding: 0; list-style: none; }
    .parts li { display: flex; align-items: center; gap: 8px; padding: 4px 0; border-bottom: 1px solid var(--app-border); }
    .parts li span { flex: 1 1 auto; }
    .parts strong { font-variant-numeric: tabular-nums; }
    .methods { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; margin-bottom: 12px; }
    .method { height: 52px; }
    .method.active { border-color: var(--app-primary); background: var(--app-primary-soft); color: var(--app-primary); }
    .screen {
      display: flex; align-items: baseline; justify-content: space-between; padding: 12px 16px; border-radius: 8px;
      background: var(--app-hover); font-variant-numeric: tabular-nums;
    }
    .screen-label { color: var(--app-muted); }
    .screen-value { font-size: 28px; font-weight: 600; }
    .status { min-height: 22px; margin: 8px 0; font-variant-numeric: tabular-nums; }
    .status.warn { color: var(--app-danger); }
    .change { color: var(--app-success); font-size: 18px; }
    .quick { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 12px; }
    .quick-amount { flex: 1 1 0; min-width: 72px; height: 48px; font-variant-numeric: tabular-nums; }
    .keypad { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; }
    .key { height: 52px; font-size: 22px; }
    .spacer { flex: 1 1 auto; }
  `]
})
export class TenderDialogComponent {
  private readonly dialogRef = inject<MatDialogRef<TenderDialogComponent, SaleTender[]>>(MatDialogRef);
  readonly data = inject<TenderData>(MAT_DIALOG_DATA);

  readonly methods = SALE_METHODS;
  readonly labels = PAYMENT_METHOD_LABELS;
  readonly icons = PAYMENT_METHOD_ICONS;
  readonly keys = KEYS;

  /** The parts already taken. */
  parts: SaleTender[] = [];
  method: PaymentMethod = 'CASH';
  /** What was typed, with a comma; empty: the exact amount left. */
  entry = '';

  get cashUsed(): boolean {
    return this.parts.some(part => part.method === 'CASH');
  }

  /** Left to pay before this part, in TND. */
  get remaining(): number {
    return (toMillimes(this.data.total) - this.parts.reduce((sum, part) => sum + toMillimes(part.amount), 0)) / 1000;
  }

  /** The amount typed, or all that is left. */
  get typed(): number {
    const value = Number(this.entry.replace(',', '.'));
    return this.entry === '' || Number.isNaN(value) ? this.remaining : value;
  }

  /** Only cash can be more than what is left: the change is given back. */
  get tooMuch(): boolean {
    return this.method !== 'CASH' && toMillimes(this.typed) > toMillimes(this.remaining);
  }

  /** The part of this payment, never more than what is left. */
  get amount(): number {
    return Math.min(toMillimes(this.typed), toMillimes(this.remaining)) / 1000;
  }

  get change(): number {
    return this.method === 'CASH' ? Math.max(toMillimes(this.typed) - toMillimes(this.remaining), 0) / 1000 : 0;
  }

  /** What another way must pay after this part. */
  get left(): number {
    return Math.max(toMillimes(this.remaining) - toMillimes(this.typed), 0) / 1000;
  }

  /** A part below what is left, while another way may still be added. */
  get canSplit(): boolean {
    return !this.tooMuch && this.amount > 0 && this.left > 0 && this.parts.length < MAX_TENDERS - 1;
  }

  /** This part pays all that is left. */
  get canConfirm(): boolean {
    return !this.tooMuch && this.left === 0;
  }

  /** The exact amount, then round banknotes above it (cash only). */
  get quickAmounts(): number[] {
    const exact = this.remaining;
    if (this.method !== 'CASH') {
      return [exact];
    }
    const notes = [5, 10, 20, 50, 100].map(step => Math.ceil(exact / step) * step).filter(note => note > exact);
    return [exact, ...Array.from(new Set(notes))].slice(0, 4);
  }

  pick(method: PaymentMethod): void {
    this.method = method;
    this.entry = '';
  }

  setAmount(amount: number): void {
    this.entry = String(amount).replace('.', ',');
  }

  press(key: string): void {
    if (key === 'back') {
      this.entry = this.entry.slice(0, -1);
      return;
    }
    if (key === ',' && this.entry.includes(',')) {
      return;
    }
    const decimals = this.entry.split(',')[1];
    if (decimals !== undefined && decimals.length >= 3) {
      return;
    }
    this.entry = (this.entry === '' && key === ',' ? '0' : this.entry) + key;
  }

  /** Digits typed on a physical keyboard. */
  @HostListener('keydown', ['$event'])
  onKey(event: KeyboardEvent): void {
    if (/^[0-9]$/.test(event.key) || event.key === ',' || event.key === '.') {
      this.press(event.key === '.' ? ',' : event.key);
      event.preventDefault();
    } else if (event.key === 'Backspace') {
      this.press('back');
      event.preventDefault();
    } else if (event.key === 'Enter' && this.canConfirm) {
      this.confirm();
      event.preventDefault();
    }
  }

  /** Keeps this part, then asks for the rest by another way. */
  split(): void {
    if (!this.canSplit) {
      return;
    }
    this.parts = [...this.parts, this.part()];
    this.method = this.methods.find(option => option !== this.method && !(option === 'CASH' && this.cashUsed)) ?? 'CARD';
    this.entry = '';
  }

  drop(index: number): void {
    this.parts = this.parts.filter((_part, i) => i !== index);
    this.entry = '';
  }

  confirm(): void {
    if (this.canConfirm) {
      this.dialogRef.close([...this.parts, this.part()]);
    }
  }

  private part(): SaleTender {
    return { method: this.method, amount: this.amount, cashReceived: this.method === 'CASH' ? this.typed : null };
  }
}
