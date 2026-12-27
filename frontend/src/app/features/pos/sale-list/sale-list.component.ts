import { formatDate } from '@angular/common';
import { Component, LOCALE_ID, OnDestroy, OnInit, inject } from '@angular/core';
import { FormControl } from '@angular/forms';
import { MatDialog } from '@angular/material/dialog';
import { PageEvent } from '@angular/material/paginator';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Subscription, filter, forkJoin, of } from 'rxjs';

import { PAYMENT_METHOD_LABELS } from '../../../core/models/payment.models';
import { DaySales, Sale, SaleSettings } from '../../../core/models/sale.models';
import { AuthService } from '../../../core/services/auth.service';
import { SaleService } from '../../../core/services/sale.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';
import { CancelSaleDialogComponent } from '../cancel-sale-dialog/cancel-sale-dialog.component';
import { ReceiptData, ReceiptDialogComponent } from '../receipt-dialog/receipt-dialog.component';

/**
 * The sales at the counter, the latest first: his own for a cashier, all of them for the management. Above them,
 * the sales of the day (D54): today's for a cashier, by cashier and for any day for the management.
 */
@Component({
  selector: 'app-sale-list',
  templateUrl: './sale-list.component.html',
  styleUrls: ['./sale-list.component.scss']
})
export class SaleListComponent implements OnInit, OnDestroy {
  private readonly service = inject(SaleService);
  private readonly dialog = inject(MatDialog);
  private readonly snackBar = inject(MatSnackBar);
  private readonly locale = inject(LOCALE_ID);
  private request?: Subscription;
  private dayRequest?: Subscription;
  private settings: SaleSettings | null = null;

  readonly isCashier = inject(AuthService).hasAnyRole(['CASHIER']);
  readonly columns = this.isCashier
    ? ['number', 'date', 'customer', 'method', 'amount', 'actions']
    : ['number', 'date', 'cashier', 'customer', 'method', 'amount', 'actions'];
  readonly pageSize = 20;

  sales: Sale[] = [];
  page = 0;
  total = 0;
  loading = true;
  error: string | null = null;

  readonly today = this.isoDate(new Date());
  /** The day of the summary; a cashier always sees today. */
  readonly dayControl = new FormControl(this.today, { nonNullable: true });
  day: DaySales | null = null;
  dayError: string | null = null;

  ngOnInit(): void {
    this.load();
    this.loadDay();
    this.dayControl.valueChanges.subscribe(() => this.loadDay());
  }

  ngOnDestroy(): void {
    this.request?.unsubscribe();
    this.dayRequest?.unsubscribe();
  }

  loadDay(): void {
    this.dayRequest?.unsubscribe();
    this.dayError = null;
    const date = this.isCashier || !this.dayControl.value ? undefined : this.dayControl.value;
    this.dayRequest = this.service.day(date).subscribe({
      next: day => (this.day = day),
      error: (error: unknown) => {
        this.day = null;
        this.dayError = extractErrorMessage(error, 'Impossible de calculer les ventes du jour.');
      }
    });
  }

  get dayTitle(): string {
    if (!this.day || this.day.date === this.today) {
      return 'Aujourd\'hui';
    }
    return formatDate(this.day.date, 'EEEE d MMMM', this.locale);
  }

  /** A manager cancels any sale; a cashier only his sales of today, with the PIN of a manager. */
  canCancel(sale: Sale): boolean {
    return !sale.cancelled && (!this.isCashier || this.isoDate(new Date(sale.soldAt)) === this.today);
  }

  cancelTooltip(sale: Sale): string {
    return [sale.cancelReason, sale.cancelApprovedBy ? `accord de ${sale.cancelApprovedBy}` : null]
      .filter(part => !!part).join(' · ');
  }

  load(): void {
    this.request?.unsubscribe();
    this.loading = true;
    this.error = null;
    this.request = forkJoin({
      result: this.service.list(this.page, this.pageSize),
      settings: this.settings ? of(this.settings) : this.service.settings()
    }).subscribe({
      next: ({ result, settings }) => {
        this.settings = settings;
        this.sales = result.content;
        this.total = result.totalElements;
        this.loading = false;
      },
      error: (error: unknown) => {
        this.loading = false;
        this.error = extractErrorMessage(error, 'Impossible de charger les ventes.');
      }
    });
  }

  onPage(event: PageEvent): void {
    this.page = event.pageIndex;
    this.load();
  }

  methodLabel(sale: Sale): string {
    return sale.payments.length ? sale.payments.map(payment => PAYMENT_METHOD_LABELS[payment.method]).join(' + ') : '—';
  }

  cancel(sale: Sale): void {
    this.dialog
      .open<CancelSaleDialogComponent, Sale, Sale>(CancelSaleDialogComponent, { data: sale, width: '460px', maxWidth: '95vw' })
      .afterClosed()
      .pipe(filter((cancelled): cancelled is Sale => !!cancelled))
      .subscribe(cancelled => {
        this.sales = this.sales.map(candidate => (candidate.id === cancelled.id ? cancelled : candidate));
        this.snackBar.open(`Vente ${cancelled.invoiceNumber} annulée, stock rendu.`, 'OK', { duration: 5000 });
        this.loadDay();
      });
  }

  openReceipt(sale: Sale): void {
    if (this.settings) {
      this.dialog.open<ReceiptDialogComponent, ReceiptData>(ReceiptDialogComponent, {
        data: { sale, settings: this.settings, justSold: false }, width: '420px', maxWidth: '95vw'
      });
    }
  }

  /** yyyy-MM-dd in the time of the browser. */
  private isoDate(date: Date): string {
    return formatDate(date, 'yyyy-MM-dd', this.locale);
  }
}
