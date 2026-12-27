import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { FormControl } from '@angular/forms';
import { PageEvent } from '@angular/material/paginator';
import { BehaviorSubject, Subscription, catchError, debounceTime, filter, map, of, switchMap, tap } from 'rxjs';

import { Page } from '../../../core/models/page.models';
import {
  PURCHASE_STATUSES, PURCHASE_STATUS_LABELS, PURCHASE_STATUS_TONES, PurchaseOrderQuery, PurchaseOrderStatus, PurchaseOrderSummary
} from '../../../core/models/purchase.models';
import { PurchaseOrderService } from '../../../core/services/purchase-order.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';

type LoadResult = { page: Page<PurchaseOrderSummary> } | { error: string };

@Component({
  selector: 'app-purchase-list',
  templateUrl: './purchase-list.component.html'
})
export class PurchaseListComponent implements OnInit, OnDestroy {
  private readonly purchases = inject(PurchaseOrderService);
  private readonly subscriptions = new Subscription();
  private readonly query$ = new BehaviorSubject<PurchaseOrderQuery>({ q: '', status: '', page: 0, size: 10 });

  readonly columns = ['number', 'supplier', 'date', 'expected', 'total', 'status'];
  readonly statuses = PURCHASE_STATUSES;
  /** Indexed by the untyped rows of the table. */
  readonly labels: Record<string, string> = PURCHASE_STATUS_LABELS;
  readonly tones: Record<string, string> = PURCHASE_STATUS_TONES;
  readonly search = new FormControl('', { nonNullable: true });

  rows: PurchaseOrderSummary[] = [];
  total = 0;
  loading = true;
  errorMessage: string | null = null;

  get status(): PurchaseOrderStatus | '' {
    return this.query$.value.status;
  }

  get pageIndex(): number {
    return this.query$.value.page;
  }

  get pageSize(): number {
    return this.query$.value.size;
  }

  get hasFilters(): boolean {
    return this.search.value.trim() !== '' || this.status !== '';
  }

  ngOnInit(): void {
    this.subscriptions.add(this.search.valueChanges.pipe(
      debounceTime(300),
      map(q => q.trim()),
      filter(q => q !== this.query$.value.q)
    ).subscribe(q => this.patchQuery({ q, page: 0 })));

    this.subscriptions.add(this.query$.pipe(
      tap(() => {
        this.loading = true;
        this.errorMessage = null;
      }),
      switchMap(query => this.purchases.list(query).pipe(
        map((page): LoadResult => ({ page })),
        catchError((error: unknown) => of<LoadResult>({ error: extractErrorMessage(error, 'Impossible de charger les bons de commande.') }))
      ))
    ).subscribe(result => {
      this.loading = false;
      if ('page' in result) {
        this.rows = result.page.content;
        this.total = result.page.totalElements;
      } else {
        this.errorMessage = result.error;
      }
    }));
  }

  ngOnDestroy(): void {
    this.subscriptions.unsubscribe();
  }

  onStatusChange(status: PurchaseOrderStatus | ''): void {
    this.patchQuery({ status, page: 0 });
  }

  resetFilters(): void {
    this.search.setValue('', { emitEvent: false });
    this.patchQuery({ q: '', status: '', page: 0 });
  }

  onPage(event: PageEvent): void {
    this.patchQuery({ page: event.pageIndex, size: event.pageSize });
  }

  reload(): void {
    this.patchQuery({});
  }

  private patchQuery(partial: Partial<PurchaseOrderQuery>): void {
    this.query$.next({ ...this.query$.value, ...partial });
  }
}
