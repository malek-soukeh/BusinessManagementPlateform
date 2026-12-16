import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { FormControl } from '@angular/forms';
import { PageEvent } from '@angular/material/paginator';
import { ActivatedRoute, Router } from '@angular/router';
import {
  BehaviorSubject, Subscription, catchError, debounceTime, filter, map, of, switchMap, tap
} from 'rxjs';

import { Page } from '../../../core/models/page.models';
import {
  QUOTE_STATUSES, QUOTE_STATUS_LABELS, QUOTE_STATUS_TONES, QuoteQuery, QuoteStatus, QuoteSummary, isQuoteOutdated
} from '../../../core/models/quote.models';
import { todayIso } from '../../../core/models/invoice.models';
import { AuthService } from '../../../core/services/auth.service';
import { QuoteService } from '../../../core/services/quote.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';

type LoadResult = { page: Page<QuoteSummary> } | { error: string };

@Component({
  selector: 'app-quote-list',
  templateUrl: './quote-list.component.html',
  styleUrls: ['./quote-list.component.scss']
})
export class QuoteListComponent implements OnInit, OnDestroy {
  private readonly quotes = inject(QuoteService);
  private readonly auth = inject(AuthService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly subscriptions = new Subscription();
  private readonly query$ = new BehaviorSubject<QuoteQuery>({
    q: '',
    status: this.initialStatus(),
    // A customer page can open the list with ?customerId=<id>.
    customerId: this.initialCustomer(),
    page: 0,
    size: 10
  });

  /** The API only gives an employee his own quotes: the author column says nothing to him. */
  readonly isEmployee = !this.auth.hasAnyRole(['ADMIN', 'MANAGER']);
  readonly columns = this.isEmployee
    ? ['number', 'customer', 'validUntil', 'amount', 'status']
    : ['number', 'customer', 'validUntil', 'amount', 'status', 'author'];
  readonly statuses = QUOTE_STATUSES;
  readonly today = todayIso();
  readonly search = new FormControl('', { nonNullable: true });
  readonly skeletonRows = [0, 1, 2, 3, 4];

  rows: QuoteSummary[] = [];
  total = 0;
  loading = true;
  errorMessage: string | null = null;

  get query(): QuoteQuery {
    return this.query$.value;
  }

  /** Name of the customer the list is filtered on, read from the loaded quotes. */
  get customerFilterName(): string | null {
    const id = this.query.customerId;
    return id === null ? null : this.rows.find(row => row.customerId === id)?.customerName ?? `#${id}`;
  }

  ngOnInit(): void {
    this.subscriptions.add(
      this.search.valueChanges
        .pipe(
          debounceTime(300),
          map(q => q.trim()),
          // Compared with the current query, not with the previous keystroke: a reset changes the query.
          filter(q => q !== this.query$.value.q)
        )
        .subscribe(q => this.patchQuery({ q, page: 0 }))
    );

    this.subscriptions.add(
      this.query$
        .pipe(
          tap(() => {
            this.loading = true;
            this.errorMessage = null;
          }),
          switchMap(query =>
            this.quotes.list(query).pipe(
              map((page): LoadResult => ({ page })),
              catchError((error: unknown) =>
                of<LoadResult>({ error: extractErrorMessage(error, 'Impossible de charger les devis.') }))
            )
          )
        )
        .subscribe(result => {
          this.loading = false;
          if ('page' in result) {
            this.rows = result.page.content;
            this.total = result.page.totalElements;
          } else {
            this.errorMessage = result.error;
          }
        })
    );
  }

  ngOnDestroy(): void {
    this.subscriptions.unsubscribe();
  }

  get hasFilters(): boolean {
    return this.search.value.trim() !== '' || this.query.status !== '' || this.query.customerId !== null;
  }

  resetFilters(): void {
    // Without event: the debounced search would send a second request.
    this.search.setValue('', { emitEvent: false });
    if (this.query.customerId !== null) {
      this.removeCustomerParam();
    }
    this.patchQuery({ q: '', status: '', customerId: null, page: 0 });
  }

  statusFilterLabel(status: QuoteStatus | ''): string {
    return status === '' ? 'Tous' : QUOTE_STATUS_LABELS[status];
  }

  onStatusChange(status: QuoteStatus | ''): void {
    this.patchQuery({ status, page: 0 });
  }

  clearCustomer(): void {
    this.patchQuery({ customerId: null, page: 0 });
    this.removeCustomerParam();
  }

  /** Keeps the address in line with the filters: the customer filter comes from ?customerId=. */
  private removeCustomerParam(): void {
    this.router.navigate([], { relativeTo: this.route, queryParams: { customerId: null }, queryParamsHandling: 'merge' });
  }

  onPage(event: PageEvent): void {
    this.patchQuery({ page: event.pageIndex, size: event.pageSize });
  }

  reload(): void {
    this.patchQuery({});
  }

  statusLabel(status: QuoteStatus): string {
    return QUOTE_STATUS_LABELS[status];
  }

  statusTone(status: QuoteStatus): string {
    return `tone-${QUOTE_STATUS_TONES[status]}`;
  }

  /** A draft or sent quote whose validity date is past: the daily job will flag it expired. */
  isOutdated(quote: QuoteSummary): boolean {
    return (quote.status === 'DRAFT' || quote.status === 'SENT') && isQuoteOutdated(quote.validUntil, this.today);
  }

  private initialStatus(): QuoteStatus | '' {
    const status = this.route.snapshot.queryParamMap.get('status') as QuoteStatus | null;
    return status && QUOTE_STATUSES.includes(status) ? status : '';
  }

  private initialCustomer(): number | null {
    const id = Number(this.route.snapshot.queryParamMap.get('customerId'));
    return Number.isInteger(id) && id > 0 ? id : null;
  }

  private patchQuery(partial: Partial<QuoteQuery>): void {
    this.query$.next({ ...this.query$.value, ...partial });
  }
}
