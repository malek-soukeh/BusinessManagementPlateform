import { DOCUMENT } from '@angular/common';
import { Component, Input, OnChanges, SimpleChanges, inject } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';

import { CreditNote, Invoice } from '../../../core/models/invoice.models';
import { PAYMENT_METHOD_LABELS, PaymentMethod } from '../../../core/models/payment.models';
import { InvoiceService } from '../../../core/services/invoice.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';

/** The credit notes of an invoice, with their PDF. Shows nothing while the invoice has none. */
@Component({
  selector: 'app-invoice-credit-notes',
  template: `
    <section class="panel credit-notes no-print" aria-label="Avoirs" *ngIf="invoice.creditedAmount">
      <h2 class="panel-title">Avoirs</h2>
      <app-skeleton *ngIf="!notes.length && !error" height="40px"></app-skeleton>
      <p class="error" role="alert" *ngIf="error">
        {{ error }} <button mat-button color="primary" type="button" (click)="load()">Réessayer</button>
      </p>
      <ul class="compact-list" *ngIf="notes.length">
        <li class="compact-row" *ngFor="let note of notes">
          <div class="compact-main">
            <span class="compact-title">{{ note.creditNoteNumber }} · {{ note.reason }}</span>
            <span class="compact-sub">
              {{ note.issueDate | date: 'dd/MM/yyyy' }} ·
              <ng-container *ngFor="let item of note.items; let last = last">{{ item.quantity }} × {{ item.productName }}{{ last ? '' : ', ' }}</ng-container>
              · {{ note.restocked ? 'remis en stock' : 'non remis en stock' }}
            </span>
            <span class="compact-sub" *ngIf="note.refundAmount > 0 && note.refundMethod">
              Remboursé : {{ note.refundAmount | number: '1.3-3' }} TND ({{ methodLabel(note.refundMethod) }})
            </span>
          </div>
          <span class="compact-amount">− {{ note.totalAmount | number: '1.3-3' }} TND</span>
          <button
            mat-icon-button type="button" class="pdf" matTooltip="Télécharger l'avoir" [disabled]="downloading"
            [attr.aria-label]="'Télécharger l\\'avoir ' + note.creditNoteNumber" (click)="download(note)"
          ><mat-icon>picture_as_pdf</mat-icon></button>
        </li>
      </ul>
    </section>
  `,
  styles: ['.credit-notes { margin-top: 16px; } .error { margin: 0; color: var(--app-danger); }']
})
export class InvoiceCreditNotesComponent implements OnChanges {
  private readonly invoices = inject(InvoiceService);
  private readonly snackBar = inject(MatSnackBar);
  private readonly document = inject(DOCUMENT);

  @Input({ required: true }) invoice!: Invoice;

  notes: CreditNote[] = [];
  error: string | null = null;
  downloading = false;

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['invoice'] && this.invoice.creditedAmount) {
      this.load();
    }
  }

  load(): void {
    this.error = null;
    this.invoices.creditNotes(this.invoice.id).subscribe({
      next: notes => (this.notes = notes),
      error: (error: unknown) => (this.error = extractErrorMessage(error, 'Impossible de charger les avoirs.'))
    });
  }

  methodLabel(method: PaymentMethod): string {
    return PAYMENT_METHOD_LABELS[method].toLowerCase();
  }

  download(note: CreditNote): void {
    this.downloading = true;
    this.invoices.downloadCreditNotePdf(this.invoice.id, note.id).subscribe({
      next: pdf => {
        this.downloading = false;
        const url = URL.createObjectURL(pdf);
        const link = this.document.createElement('a');
        link.href = url;
        link.download = `avoir-${note.creditNoteNumber}.pdf`;
        link.click();
        setTimeout(() => URL.revokeObjectURL(url));
      },
      error: () => {
        this.downloading = false;
        this.snackBar.open('Le PDF de l\'avoir n\'a pas pu être téléchargé. Réessayez.', 'OK', { duration: 5000 });
      }
    });
  }
}
