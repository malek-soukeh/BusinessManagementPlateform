import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { FormControl } from '@angular/forms';
import { PageEvent } from '@angular/material/paginator';
import {
  BehaviorSubject, Subscription, catchError, debounceTime, filter, map, of, switchMap, tap
} from 'rxjs';

import { AuditLog, AuditLogQuery } from '../../core/models/audit-log.models';
import { Page } from '../../core/models/page.models';
import { AuditLogService } from '../../core/services/audit-log.service';
import { extractErrorMessage } from '../../core/utils/http-error.util';
import { ACTION_GROUPS, ENTITY_TYPES, actionLabel, actionTone, entityTypeLabel, newStatusLabel } from './audit-labels';

type LoadResult = { page: Page<AuditLog> } | { error: string };

/** The audit trail: read-only, newest first. Reserved to administrators and managers. */
@Component({
  selector: 'app-audit-log-list',
  templateUrl: './audit-log-list.component.html',
  styleUrls: ['./audit-log-list.component.scss']
})
export class AuditLogListComponent implements OnInit, OnDestroy {
  private readonly auditLogService = inject(AuditLogService);
  private readonly subscriptions = new Subscription();
  private readonly query$ = new BehaviorSubject<AuditLogQuery>({
    q: '', action: '', entityType: '', from: '', to: '', page: 0, size: 20
  });

  readonly columns = ['date', 'user', 'action', 'target', 'request'];
  readonly search = new FormControl('', { nonNullable: true });
  readonly from = new FormControl('', { nonNullable: true });
  readonly to = new FormControl('', { nonNullable: true });
  readonly actionGroups = ACTION_GROUPS;
  readonly entityTypes = ENTITY_TYPES;
  readonly actionLabel = actionLabel;
  readonly entityTypeLabel = entityTypeLabel;
  readonly newStatusLabel = newStatusLabel;

  logs: AuditLog[] = [];
  total = 0;
  loading = true;
  errorMessage: string | null = null;

  get action(): string {
    return this.query$.value.action;
  }

  get entityType(): string {
    return this.query$.value.entityType;
  }

  get pageIndex(): number {
    return this.query$.value.page;
  }

  get pageSize(): number {
    return this.query$.value.size;
  }

  /** Any filter is in use. */
  get hasFilters(): boolean {
    return this.search.value.trim() !== '' || this.action !== '' || this.entityType !== ''
      || this.from.value !== '' || this.to.value !== '';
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
    this.subscriptions.add(this.from.valueChanges.subscribe(from => this.patchQuery({ from, page: 0 })));
    this.subscriptions.add(this.to.valueChanges.subscribe(to => this.patchQuery({ to, page: 0 })));

    this.subscriptions.add(
      this.query$
        .pipe(
          tap(() => {
            this.loading = true;
            this.errorMessage = null;
          }),
          switchMap(query =>
            this.auditLogService.list(query).pipe(
              map((page): LoadResult => ({ page })),
              catchError((error: unknown) =>
                of<LoadResult>({ error: extractErrorMessage(error, 'Impossible de charger le journal d\'audit.') }))
            )
          )
        )
        .subscribe(result => {
          this.loading = false;
          if ('page' in result) {
            this.logs = result.page.content;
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

  tone(action: string): string {
    return actionTone(action);
  }

  onActionChange(action: string): void {
    this.patchQuery({ action, page: 0 });
  }

  onEntityTypeChange(entityType: string): void {
    this.patchQuery({ entityType, page: 0 });
  }

  onPage(event: PageEvent): void {
    this.patchQuery({ page: event.pageIndex, size: event.pageSize });
  }

  resetFilters(): void {
    // Without event: the debounced search would send a second request.
    this.search.setValue('', { emitEvent: false });
    this.from.setValue('', { emitEvent: false });
    this.to.setValue('', { emitEvent: false });
    this.patchQuery({ q: '', action: '', entityType: '', from: '', to: '', page: 0 });
  }

  reload(): void {
    this.patchQuery({});
  }

  trackById(_index: number, log: AuditLog): number {
    return log.id;
  }

  private patchQuery(partial: Partial<AuditLogQuery>): void {
    this.query$.next({ ...this.query$.value, ...partial });
  }
}
