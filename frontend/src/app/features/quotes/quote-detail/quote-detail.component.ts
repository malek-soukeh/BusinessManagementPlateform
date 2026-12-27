import { DOCUMENT } from '@angular/common';
import { VatLine, vatLines } from '../../../core/models/vat.models';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, Router } from '@angular/router';
import { Observable, filter, switchMap, tap } from 'rxjs';

import { todayIso } from '../../../core/models/invoice.models';
import {
  CONVERTIBLE_QUOTE_STATUSES, QUOTE_STATUS_LABELS, QUOTE_STATUS_TONES, QUOTE_TRANSITIONS, Quote, QuoteStatus,
  isQuoteOutdated
} from '../../../core/models/quote.models';
import { QuoteService } from '../../../core/services/quote.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';
import {
  ConfirmDialogComponent, ConfirmDialogData
} from '../../../shared/components/confirm-dialog/confirm-dialog.component';
import { ExtendQuoteDialogComponent } from '../extend-quote-dialog/extend-quote-dialog.component';

/** The normal path of a quote; a refused or expired quote leaves it. */
const WORKFLOW: QuoteStatus[] = ['DRAFT', 'SENT', 'ACCEPTED', 'CONVERTED'];

const ACTION_LABELS: Partial<Record<QuoteStatus, string>> = {
  SENT: 'Marquer envoyé',
  ACCEPTED: 'Accepté par le client',
  REJECTED: 'Refusé par le client'
};

const ACTION_ICONS: Partial<Record<QuoteStatus, string>> = {
  SENT: 'send',
  ACCEPTED: 'thumb_up',
  REJECTED: 'thumb_down'
};

/** A quote: its life, its lines and totals, its PDF; turned into an order in one click once sent. */
@Component({
  selector: 'app-quote-detail',
  templateUrl: './quote-detail.component.html',
  styleUrls: ['./quote-detail.component.scss']
})
export class QuoteDetailComponent implements OnInit {
  get taxes(): VatLine[] {
    return this.quote ? vatLines(this.quote) : [];
  }

  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly quotes = inject(QuoteService);
  private readonly dialog = inject(MatDialog);
  private readonly snackBar = inject(MatSnackBar);
  private readonly document = inject(DOCUMENT);

  readonly workflow = WORKFLOW;
  readonly columns = ['product', 'quantity', 'unitPrice', 'subtotal'];
  readonly today = todayIso();

  quoteId: number | null = null;
  quote: Quote | null = null;
  loading = true;
  loadError: string | null = null;
  /** A change is being saved. */
  busy = false;
  downloading = false;
  actionError: string | null = null;

  /** Draft or sent quote whose validity date is past: it can only be refused (or wait for expiry). */
  get outdated(): boolean {
    const quote = this.quote;
    return quote !== null && (quote.status === 'DRAFT' || quote.status === 'SENT')
      && isQuoteOutdated(quote.validUntil, this.today);
  }

  /** The status changes offered: those of the API, without sending or accepting an outdated quote. */
  get actions(): QuoteStatus[] {
    if (!this.quote) {
      return [];
    }
    const moves = QUOTE_TRANSITIONS[this.quote.status];
    return this.outdated ? moves.filter(status => status === 'REJECTED') : moves;
  }

  get canConvert(): boolean {
    return this.quote !== null && CONVERTIBLE_QUOTE_STATUSES.includes(this.quote.status) && !this.outdated;
  }

  /** Expired, or about to be: a new date opens it again. */
  get canExtend(): boolean {
    return this.outdated || this.quote?.status === 'EXPIRED';
  }

  get canEdit(): boolean {
    return this.quote?.status === 'DRAFT';
  }

  get itemCount(): number {
    return this.quote?.items.reduce((sum, item) => sum + item.quantity, 0) ?? 0;
  }

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    if (!Number.isInteger(id) || id <= 0) {
      this.loading = false;
      this.loadError = 'Devis introuvable.';
      return;
    }
    this.quoteId = id;
    this.load();
  }

  load(): void {
    if (this.quoteId === null) {
      return;
    }
    this.loading = true;
    this.loadError = null;
    this.quotes.get(this.quoteId).subscribe({
      next: quote => {
        this.quote = quote;
        this.loading = false;
      },
      error: (error: unknown) => {
        this.loading = false;
        // The API answers 404 as well when an employee opens a quote he did not make.
        this.loadError = error instanceof HttpErrorResponse && error.status === 404
          ? 'Devis introuvable.'
          : extractErrorMessage(error, 'Impossible de charger le devis.');
      }
    });
  }

  statusLabel(status: QuoteStatus): string {
    return QUOTE_STATUS_LABELS[status];
  }

  statusTone(status: QuoteStatus): string {
    return `tone-${QUOTE_STATUS_TONES[status]}`;
  }

  actionLabel(status: QuoteStatus): string {
    return ACTION_LABELS[status] ?? '';
  }

  actionIcon(status: QuoteStatus): string {
    return ACTION_ICONS[status] ?? '';
  }

  /** A step of the path already reached by the quote. */
  isDone(step: QuoteStatus): boolean {
    if (!this.quote || !WORKFLOW.includes(this.quote.status)) {
      return false;
    }
    return WORKFLOW.indexOf(step) <= WORKFLOW.indexOf(this.quote.status);
  }

  changeStatus(target: QuoteStatus): void {
    const quote = this.quote;
    if (!quote) {
      return;
    }
    this.confirmThen(this.statusConfirmation(quote, target), () => this.quotes.changeStatus(quote.id, target))
      .subscribe({
        next: updated => {
          this.busy = false;
          this.quote = updated;
          this.snackBar.open(`Devis ${updated.quoteNumber} : ${this.statusLabel(updated.status).toLowerCase()}.`,
            'OK', { duration: 4000 });
        },
        error: (error: unknown) => this.fail(error, 'Changement de statut impossible.')
      });
  }

  extend(): void {
    if (!this.quote) {
      return;
    }
    this.dialog
      .open<ExtendQuoteDialogComponent, Quote, Quote>(ExtendQuoteDialogComponent, {
        data: this.quote, width: '440px', maxWidth: '95vw'
      })
      .afterClosed()
      .pipe(filter((extended): extended is Quote => !!extended))
      .subscribe(extended => {
        this.quote = extended;
        this.actionError = null;
        this.snackBar.open(`Devis ${extended.quoteNumber} prolongé.`, 'OK', { duration: 4000 });
      });
  }

  /** Creates the order and opens it: the quote keeps the link. */
  convert(): void {
    const quote = this.quote;
    if (!quote) {
      return;
    }
    const data: ConfirmDialogData = {
      title: 'Transformer en commande',
      message: `Une commande en attente sera créée pour ${quote.customerName}, avec les ${quote.items.length} ligne(s) `
        + `et les prix du devis ${quote.quoteNumber}. Le stock est vérifié maintenant et pris à la confirmation.`,
      confirmLabel: 'Créer la commande'
    };
    this.confirmThen(data, () => this.quotes.convert(quote.id)).subscribe({
      next: updated => {
        this.busy = false;
        this.quote = updated;
        this.snackBar.open(`Commande ${updated.orderNumber} créée à partir du devis ${updated.quoteNumber}.`,
          'OK', { duration: 5000 });
        if (updated.orderId !== null) {
          this.router.navigate(['/orders', updated.orderId]);
        }
      },
      error: (error: unknown) => this.fail(error, 'Transformation en commande impossible.')
    });
  }

  /** Downloads the PDF made by the API: the call carries the token, so a plain link would not do. */
  downloadPdf(): void {
    const quote = this.quote;
    if (!quote || this.downloading) {
      return;
    }
    this.downloading = true;
    this.quotes.downloadPdf(quote.id).subscribe({
      next: pdf => {
        this.downloading = false;
        const url = URL.createObjectURL(pdf);
        const link = this.document.createElement('a');
        link.href = url;
        link.download = `devis-${quote.quoteNumber}.pdf`;
        link.click();
        setTimeout(() => URL.revokeObjectURL(url));
      },
      error: () => {
        this.downloading = false;
        this.snackBar.open('Le PDF du devis n\'a pas pu être téléchargé. Réessayez.', 'OK', { duration: 5000 });
      }
    });
  }

  private confirmThen(data: ConfirmDialogData, action: () => Observable<Quote>): Observable<Quote> {
    return this.dialog
      .open<ConfirmDialogComponent, ConfirmDialogData, boolean>(ConfirmDialogComponent, { data })
      .afterClosed()
      .pipe(
        filter(confirmed => confirmed === true),
        tap(() => {
          this.busy = true;
          this.actionError = null;
        }),
        switchMap(action)
      );
  }

  private fail(error: unknown, fallback: string): void {
    this.busy = false;
    this.actionError = extractErrorMessage(error, fallback);
  }

  private statusConfirmation(quote: Quote, target: QuoteStatus): ConfirmDialogData {
    switch (target) {
      case 'SENT':
        return {
          title: 'Devis envoyé',
          message: `Le devis ${quote.quoteNumber} a été envoyé au client ? Il ne pourra plus être modifié.`,
          confirmLabel: 'Marquer envoyé'
        };
      case 'ACCEPTED':
        return {
          title: 'Devis accepté',
          message: `Le client a accepté le devis ${quote.quoteNumber} ? Vous pourrez ensuite le transformer en commande.`,
          confirmLabel: 'Marquer accepté'
        };
      default:
        return {
          title: 'Devis refusé',
          message: `Le client a refusé le devis ${quote.quoteNumber} ? Cette action est définitive.`,
          confirmLabel: 'Marquer refusé',
          destructive: true
        };
    }
  }
}
