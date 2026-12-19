import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { PageEvent } from '@angular/material/paginator';
import { Subscription, forkJoin, of } from 'rxjs';

import { PAYMENT_METHOD_LABELS } from '../../../core/models/payment.models';
import { Sale, SaleSettings } from '../../../core/models/sale.models';
import { AuthService } from '../../../core/services/auth.service';
import { SaleService } from '../../../core/services/sale.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';
import { ReceiptData, ReceiptDialogComponent } from '../receipt-dialog/receipt-dialog.component';

/** The sales at the counter, the latest first: his own for a cashier, all of them for the management. */
@Component({
  selector: 'app-sale-list',
  templateUrl: './sale-list.component.html'
})
export class SaleListComponent implements OnInit, OnDestroy {
  private readonly service = inject(SaleService);
  private readonly dialog = inject(MatDialog);
  private request?: Subscription;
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

  ngOnInit(): void {
    this.load();
  }

  ngOnDestroy(): void {
    this.request?.unsubscribe();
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
    return sale.method ? PAYMENT_METHOD_LABELS[sale.method] : '—';
  }

  openReceipt(sale: Sale): void {
    if (this.settings) {
      this.dialog.open<ReceiptDialogComponent, ReceiptData>(ReceiptDialogComponent, {
        data: { sale, settings: this.settings, justSold: false }, width: '420px', maxWidth: '95vw'
      });
    }
  }
}
