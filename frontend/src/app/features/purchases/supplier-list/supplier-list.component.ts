import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { FormControl } from '@angular/forms';
import { PageEvent } from '@angular/material/paginator';
import { MatSnackBar } from '@angular/material/snack-bar';
import { BehaviorSubject, Subscription, catchError, debounceTime, filter, map, of, switchMap, tap } from 'rxjs';

import { Page } from '../../../core/models/page.models';
import { Supplier, SupplierQuery } from '../../../core/models/purchase.models';
import { SupplierService } from '../../../core/services/supplier.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';

type LoadResult = { page: Page<Supplier> } | { error: string };

@Component({
  selector: 'app-supplier-list',
  templateUrl: './supplier-list.component.html'
})
export class SupplierListComponent implements OnInit, OnDestroy {
  private readonly suppliers = inject(SupplierService);
  private readonly snackBar = inject(MatSnackBar);
  private readonly subscriptions = new Subscription();
  private readonly query$ = new BehaviorSubject<SupplierQuery>({ q: '', active: true, page: 0, size: 10 });

  readonly columns = ['name', 'phone', 'taxNumber', 'status', 'actions'];
  readonly search = new FormControl('', { nonNullable: true });

  rows: Supplier[] = [];
  total = 0;
  loading = true;
  errorMessage: string | null = null;

  get active(): boolean | null {
    return this.query$.value.active;
  }

  get pageIndex(): number {
    return this.query$.value.page;
  }

  get pageSize(): number {
    return this.query$.value.size;
  }

  get hasFilters(): boolean {
    return this.search.value.trim() !== '' || this.active !== true;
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
      switchMap(query => this.suppliers.list(query).pipe(
        map((page): LoadResult => ({ page })),
        catchError((error: unknown) => of<LoadResult>({ error: extractErrorMessage(error, 'Impossible de charger les fournisseurs.') }))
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

  activeLabel(active: boolean | null): string {
    return active === true ? 'Actifs' : active === false ? 'Inactifs' : 'Tous';
  }

  onActiveChange(active: boolean | null): void {
    this.patchQuery({ active, page: 0 });
  }

  resetFilters(): void {
    this.search.setValue('', { emitEvent: false });
    this.patchQuery({ q: '', active: true, page: 0 });
  }

  onPage(event: PageEvent): void {
    this.patchQuery({ page: event.pageIndex, size: event.pageSize });
  }

  reload(): void {
    this.patchQuery({});
  }

  setActive(supplier: Supplier, active: boolean): void {
    (active ? this.suppliers.activate(supplier.id) : this.suppliers.deactivate(supplier.id)).subscribe({
      next: () => {
        this.snackBar.open(active ? 'Fournisseur réactivé.' : 'Fournisseur désactivé.', 'OK', { duration: 4000 });
        this.reload();
      },
      error: (error: unknown) => this.snackBar.open(extractErrorMessage(error, 'Modification impossible.'), 'OK', { duration: 5000 })
    });
  }

  private patchQuery(partial: Partial<SupplierQuery>): void {
    this.query$.next({ ...this.query$.value, ...partial });
  }
}
