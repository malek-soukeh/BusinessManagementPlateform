import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { FormControl, Validators } from '@angular/forms';
import { MatDialog } from '@angular/material/dialog';
import {
  Subject, Subscription, catchError, debounceTime, distinctUntilChanged, forkJoin, map, merge, of, startWith, switchMap
} from 'rxjs';

import { PAYMENT_METHOD_ICONS, PAYMENT_METHOD_LABELS, PaymentMethod, toMillimes } from '../../../core/models/payment.models';
import { Product } from '../../../core/models/product.models';
import {
  SALE_METHODS, Sale, SaleCustomer, SalePayload, SaleSettings, SaleTotals, newRequestId, saleTotals, withTax
} from '../../../core/models/sale.models';
import { ProductService } from '../../../core/services/product.service';
import { SaleService } from '../../../core/services/sale.service';
import { apiErrorCode, extractErrorMessage } from '../../../core/utils/http-error.util';
import { maxDecimals } from '../../../shared/validators';
import { ReceiptData, ReceiptDialogComponent } from '../receipt-dialog/receipt-dialog.component';

export interface CartLine {
  product: Product;
  quantity: number;
}

const RESULTS = 12;

/** Refusals that mean the prices or the stock shown are out of date. */
const OUTDATED = ['SALE_TOTAL_CHANGED', 'INSUFFICIENT_STOCK', 'PRODUCT_INACTIVE'];

/** The cash register: search, cart with tax, payment, receipt. One call records the whole sale. */
@Component({
  selector: 'app-cash-register',
  templateUrl: './cash-register.component.html',
  styleUrls: ['./cash-register.component.scss']
})
export class CashRegisterComponent implements OnInit, OnDestroy {
  private readonly sales = inject(SaleService);
  private readonly products = inject(ProductService);
  private readonly dialog = inject(MatDialog);
  private readonly subscriptions = new Subscription();
  private readonly reloadResults$ = new Subject<void>();
  private requestId = newRequestId();

  readonly methods = SALE_METHODS;
  readonly methodLabels = PAYMENT_METHOD_LABELS;
  readonly methodIcons = PAYMENT_METHOD_ICONS;

  settings: SaleSettings | null = null;
  loadError: string | null = null;

  readonly search = new FormControl('', { nonNullable: true });
  results: Product[] = [];
  searching = true;
  searchError: string | null = null;
  /** Why Enter added nothing. */
  searchNote: string | null = null;

  cart: CartLine[] = [];
  readonly customer = new FormControl<SaleCustomer | string>('', { nonNullable: true });
  customerOptions: SaleCustomer[] = [];
  method: PaymentMethod = 'CASH';
  readonly cash = new FormControl<number | null>(null, [Validators.min(0), maxDecimals(3)]);

  selling = false;
  errorMessage: string | null = null;
  /** The answer of the last sale was lost: it may be recorded, so it can only be sent again unchanged. */
  uncertain = false;

  get totals(): SaleTotals {
    return saleTotals(
      this.cart.map(line => ({ unitPrice: line.product.sellingPrice, quantity: line.quantity })),
      this.settings ?? { taxRate: 0, stampDuty: 0 });
  }

  /** The customer picked in the list, null for a sale without a name. */
  get selectedCustomer(): SaleCustomer | null {
    return typeof this.customer.value === 'object' ? this.customer.value : null;
  }

  /** A name was typed but not picked: the invoice would silently lose it. */
  get customerNotPicked(): boolean {
    return typeof this.customer.value === 'string' && this.customer.value.trim() !== '';
  }

  /** What to give back, null when nothing was typed; negative when there is not enough. */
  get change(): number | null {
    const received = this.cash.value;
    return this.method !== 'CASH' || received === null
      ? null
      : (toMillimes(received) - toMillimes(this.totals.total)) / 1000;
  }

  get canSell(): boolean {
    return this.settings !== null && this.cart.length > 0 && !this.selling && !this.customerNotPicked
      && (this.method !== 'CASH' || (!this.cash.invalid && (this.change ?? 0) >= 0));
  }

  ngOnInit(): void {
    this.loadSettings();
    const typed$ = this.search.valueChanges.pipe(debounceTime(250), distinctUntilChanged());
    this.subscriptions.add(merge(typed$, this.reloadResults$).pipe(
      startWith(null),
      switchMap(() => this.find(this.search.value).pipe(
        map(results => ({ results, error: null as string | null })),
        catchError((error: unknown) => of({
          results: [] as Product[], error: extractErrorMessage(error, 'Impossible de chercher les produits.')
        }))
      ))
    ).subscribe(({ results, error }) => {
      this.results = results;
      this.searchError = error;
      this.searching = false;
    }));

    this.subscriptions.add(this.customer.valueChanges.pipe(
      debounceTime(250),
      switchMap(value => typeof value === 'string' && value.trim().length >= 2
        ? this.sales.customers(value.trim()).pipe(catchError(() => of<SaleCustomer[]>([])))
        : of<SaleCustomer[]>([]))
    ).subscribe(options => (this.customerOptions = options)));
  }

  ngOnDestroy(): void {
    this.subscriptions.unsubscribe();
  }

  loadSettings(): void {
    this.loadError = null;
    this.sales.settings().subscribe({
      next: settings => (this.settings = settings),
      error: (error: unknown) => (this.loadError = extractErrorMessage(error, 'Impossible d\'ouvrir la caisse.'))
    });
  }

  reloadResults(): void {
    this.reloadResults$.next();
  }

  priceWithTax(product: Product): number {
    return withTax(product.sellingPrice, this.settings?.taxRate ?? 0);
  }

  lineTotal(line: CartLine): number {
    return withTax(line.product.sellingPrice * line.quantity, this.settings?.taxRate ?? 0);
  }

  displayCustomer(value: SaleCustomer | string): string {
    return typeof value === 'object' ? value.name : value;
  }

  trackLine(_index: number, line: CartLine): number {
    return line.product.id;
  }

  /** Enter adds the product whose reference was typed (or scanned), or the only one found. */
  onEnter(): void {
    const term = this.search.value.trim();
    if (!term || this.uncertain) {
      return;
    }
    this.searchNote = null;
    // Asked again rather than read from the list: a scanner is faster than the search while typing.
    this.subscriptions.add(this.find(term).subscribe({
      next: found => {
        const exact = found.find(product => product.reference.toLowerCase() === term.toLowerCase());
        const product = exact ?? (found.length === 1 ? found[0] : null);
        if (!product) {
          this.searchNote = found.length ? 'Plusieurs produits correspondent : choisissez dans la liste.' : 'Aucun produit trouvé.';
          return;
        }
        if (this.add(product)) {
          this.search.setValue('');
        }
      },
      error: (error: unknown) => (this.searchError = extractErrorMessage(error, 'Impossible de chercher les produits.'))
    }));
  }

  /** One more of this product; false when the stock does not allow it. */
  add(product: Product): boolean {
    const line = this.cart.find(candidate => candidate.product.id === product.id);
    const wanted = (line?.quantity ?? 0) + 1;
    if (this.uncertain || this.selling) {
      return false;
    }
    if (wanted > product.quantity) {
      this.searchNote = `${product.name} : stock épuisé (${product.quantity} disponible(s)).`;
      return false;
    }
    this.searchNote = null;
    this.errorMessage = null;
    if (line) {
      line.product = product;
      line.quantity = wanted;
    } else {
      this.cart = [...this.cart, { product, quantity: 1 }];
    }
    return true;
  }

  /** Keeps the quantity between 1 and the stock, and shows the one kept. */
  setQuantity(line: CartLine, value: number | string, input?: HTMLInputElement): void {
    const wanted = Math.trunc(Number(value)) || 1;
    line.quantity = Math.max(1, Math.min(wanted, line.product.quantity));
    this.errorMessage = null;
    if (input) {
      input.value = String(line.quantity);
    }
  }

  remove(line: CartLine): void {
    this.cart = this.cart.filter(candidate => candidate !== line);
    this.errorMessage = null;
  }

  clear(): void {
    this.cart = [];
    this.customer.setValue('');
    this.cash.reset();
    this.method = 'CASH';
    this.errorMessage = null;
  }

  setMethod(method: PaymentMethod): void {
    this.method = method;
    this.cash.reset();
  }

  sell(): void {
    if (!this.canSell || !this.settings) {
      return;
    }
    const payload: SalePayload = {
      requestId: this.requestId,
      customerId: this.selectedCustomer?.id ?? null,
      items: this.cart.map(line => ({ productId: line.product.id, quantity: line.quantity })),
      method: this.method,
      expectedTotal: this.totals.total,
      cashReceived: this.method === 'CASH' ? this.cash.value : null
    };
    this.selling = true;
    this.errorMessage = null;
    this.sales.sell(payload).subscribe({
      next: sale => this.sold(sale),
      error: (error: unknown) => this.refused(error)
    });
  }

  /** The cashier checked that the uncertain sale is not recorded, and starts again from the cart. */
  unlock(): void {
    this.requestId = newRequestId();
    this.setUncertain(false);
    this.errorMessage = null;
  }

  private sold(sale: Sale): void {
    this.selling = false;
    this.requestId = newRequestId();
    this.setUncertain(false);
    this.clear();
    this.search.setValue('', { emitEvent: false });
    this.reloadResults();
    if (this.settings) {
      this.dialog.open<ReceiptDialogComponent, ReceiptData>(ReceiptDialogComponent, {
        data: { sale, settings: this.settings, justSold: true }, width: '420px', maxWidth: '95vw'
      });
    }
  }

  private refused(error: unknown): void {
    this.selling = false;
    if (error instanceof HttpErrorResponse && (error.status === 0 || error.status >= 500)) {
      this.setUncertain(true);
      return;
    }
    // Refused for sure: nothing was recorded, the cart can change.
    this.setUncertain(false);
    this.errorMessage = extractErrorMessage(error, 'La vente n\'a pas pu être enregistrée. Réessayez.');
    if (OUTDATED.includes(apiErrorCode(error) ?? '')) {
      this.refreshCart();
    }
  }

  private setUncertain(uncertain: boolean): void {
    this.uncertain = uncertain;
    for (const control of [this.customer, this.cash]) {
      uncertain ? control.disable({ emitEvent: false }) : control.enable({ emitEvent: false });
    }
  }

  /** Reads the products again: new prices, quantities cut to the stock, products no longer sold removed. */
  private refreshCart(): void {
    const lines = this.cart;
    this.subscriptions.add(forkJoin({
      settings: this.sales.settings(),
      products: forkJoin(lines.map(line => this.products.get(line.product.id)))
    }).subscribe({
      next: ({ settings, products }) => {
        this.settings = settings;
        this.cart = lines
          .map((line, i) => ({ product: products[i], quantity: Math.min(line.quantity, products[i].quantity) }))
          .filter(line => line.quantity > 0 && line.product.status === 'ACTIVE');
        this.reloadResults();
      },
      error: () => undefined
    }));
  }

  private find(q: string) {
    return this.products.list({ q, categoryId: null, status: 'ACTIVE', lowStock: false, page: 0, size: RESULTS })
      .pipe(map(page => page.content));
  }
}
