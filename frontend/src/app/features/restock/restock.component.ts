import { DOCUMENT } from '@angular/common';
import { formatWantedProducts } from '../../core/models/purchase.models';
import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { BehaviorSubject, Subscription, catchError, map, of, switchMap, tap } from 'rxjs';

import {
  RESTOCK_PERIODS, RESTOCK_URGENCY_LABELS, RESTOCK_URGENCY_TONES, RestockItem, RestockReport, RestockUrgency, restockCsv
} from '../../core/models/restock.models';
import { todayIso } from '../../core/models/invoice.models';
import { ReportService } from '../../core/services/report.service';
import { extractErrorMessage } from '../../core/utils/http-error.util';

type LoadResult = { report: RestockReport } | { error: string };

/** Which products to order from the suppliers, how many and how urgently (ADMIN and MANAGER). */
@Component({
  selector: 'app-restock',
  templateUrl: './restock.component.html',
  styleUrls: ['./restock.component.scss']
})
export class RestockComponent implements OnInit, OnDestroy {
  private readonly reports = inject(ReportService);
  private readonly document = inject(DOCUMENT);
  private readonly subscription = new Subscription();
  private readonly days$ = new BehaviorSubject<number>(90);

  readonly periods = RESTOCK_PERIODS;
  readonly columns = ['urgency', 'product', 'stock', 'sales', 'stockout', 'order', 'cost'];

  report: RestockReport | null = null;

  /** The products to order and their suggested quantities, for a new purchase order; empty when none. */
  get wantedProducts(): string {
    return formatWantedProducts((this.report?.items ?? [])
      .filter(item => item.suggestedQuantity > 0)
      .map(item => ({ productId: item.productId, quantity: item.suggestedQuantity })));
  }
  loading = true;
  error: string | null = null;

  get days(): number {
    return this.days$.value;
  }

  ngOnInit(): void {
    this.subscription.add(
      this.days$.pipe(
        tap(() => {
          this.loading = true;
          this.error = null;
        }),
        switchMap(days => this.reports.restock(days).pipe(
          map((report): LoadResult => ({ report })),
          catchError((error: unknown) =>
            of<LoadResult>({ error: extractErrorMessage(error, 'Impossible de calculer le réapprovisionnement.') }))
        ))
      ).subscribe(result => {
        this.loading = false;
        if ('report' in result) {
          this.report = result.report;
        } else {
          this.error = result.error;
        }
      })
    );
  }

  ngOnDestroy(): void {
    this.subscription.unsubscribe();
  }

  setDays(days: number): void {
    if (days !== this.days) {
      this.days$.next(days);
    }
  }

  reload(): void {
    this.days$.next(this.days);
  }

  urgencyLabel(urgency: RestockUrgency): string {
    return RESTOCK_URGENCY_LABELS[urgency];
  }

  urgencyTone(urgency: RestockUrgency): string {
    return `tone-${RESTOCK_URGENCY_TONES[urgency]}`;
  }

  /** "épuisé dans 5 j", "en rupture", or nothing for a product that does not sell. */
  stockoutLabel(item: RestockItem): string | null {
    if (item.available <= 0) {
      return 'en rupture';
    }
    if (item.daysLeft === null) {
      return null;
    }
    return item.daysLeft === 0 ? 'épuisé aujourd\'hui' : `épuisé dans ${item.daysLeft} j`;
  }

  /** Downloads the list as a CSV file, ready to send to a supplier or to open in Excel. */
  exportCsv(): void {
    const report = this.report;
    if (!report?.items.length) {
      return;
    }
    // The BOM tells Excel the file is UTF-8 (accents).
    const blob = new Blob(['﻿' + restockCsv(report.items)], { type: 'text/csv;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const link = this.document.createElement('a');
    link.href = url;
    link.download = `reapprovisionnement-${todayIso()}.csv`;
    link.click();
    setTimeout(() => URL.revokeObjectURL(url));
  }
}
