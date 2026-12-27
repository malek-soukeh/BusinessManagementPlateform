import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, HostListener, OnDestroy, OnInit, inject } from '@angular/core';
import { FormControl } from '@angular/forms';
import { MatDialog } from '@angular/material/dialog';
import {
  Subject, Subscription, catchError, debounceTime, distinctUntilChanged, filter, forkJoin, map, merge, of, startWith, switchMap
} from 'rxjs';

import { Product } from '../../../core/models/product.models';
import {
  Sale, SaleCategory, SaleCustomer, SalePayload, SaleSettings, SaleTender, SaleTotals, newRequestId, withTax
} from '../../../core/models/sale.models';
import { ProductService } from '../../../core/services/product.service';
import { SaleService } from '../../../core/services/sale.service';
import { apiErrorCode, extractErrorMessage } from '../../../core/utils/http-error.util';
import { LineEditorData, LineEditorDialogComponent, LineEditorResult } from '../line-editor-dialog/line-editor-dialog.component';
import { CartLine, PosCart } from '../pos-cart';
import { ReceiptData, ReceiptDialogComponent } from '../receipt-dialog/receipt-dialog.component';
import { TenderData, TenderDialogComponent } from '../tender-dialog/tender-dialog.component';

const RESULTS = 24;

/** Refusals that mean the prices or the stock shown are out of date. */
const OUTDATED = ['SALE_TOTAL_CHANGED', 'INSUFFICIENT_STOCK', 'PRODUCT_INACTIVE'];

/**
 * The cash register, made for a touch screen: the products by category on the left (a touch adds one, a scan or
 * Enter adds the product found), the ticket always in view on the right, the payment in a sheet. One call
 * records the whole sale.
 */
@Component({
  selector: 'app-cash-register',
  templateUrl: './cash-register.component.html',
  styleUrls: ['./cash-register.component.scss']
})
export class CashRegisterComponent implements OnInit, OnDestroy {
  private readonly sales = inject(SaleService);
  private readonly products = inject(ProductService);
  private readonly dialog = inject(MatDialog);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly subscriptions = new Subscription();
  private readonly reloadResults$ = new Subject<void>();
  private requestId = newRequestId();
  /** The sale whose answer was lost: only it may be sent again, unchanged. */
  private pending: SalePayload | null = null;

  settings: SaleSettings | null = null;
  loadError: string | null = null;

  categories: SaleCategory[] = [];
  categoryId: number | null = null;
  readonly search = new FormControl('', { nonNullable: true });
  results: Product[] = [];
  searching = true;
  searchError: string | null = null;
  /** Why the last product asked for was not added. */
  searchNote: string | null = null;

  readonly cart = new PosCart();
  readonly customer = new FormControl<SaleCustomer | string>('', { nonNullable: true });
  customerOptions: SaleCustomer[] = [];

  selling = false;
  errorMessage: string | null = null;

  /** The answer of the last sale was lost: it may be recorded, so it can only be sent again unchanged. */
  get uncertain(): boolean {
    return this.pending !== null;
  }

  get totals(): SaleTotals {
    return this.cart.totals(this.settings ?? { taxRate: 0, stampDuty: 0 });
  }

  /** The customer picked in the list, null for a sale without a name. */
  get selectedCustomer(): SaleCustomer | null {
    return typeof this.customer.value === 'object' ? this.customer.value : null;
  }

  /** A name was typed but not picked: the invoice would silently lose it. */
  get customerNotPicked(): boolean {
    return typeof this.customer.value === 'string' && this.customer.value.trim() !== '';
  }

  get locked(): boolean {
    return this.uncertain || this.selling;
  }

  get canCheckout(): boolean {
    return this.settings !== null && !this.cart.isEmpty && !this.selling && !this.customerNotPicked;
  }

  ngOnInit(): void {
    this.loadSettings();
    const typed$ = this.search.valueChanges.pipe(debounceTime(200), distinctUntilChanged());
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
    // A help only: without them, every product stays in one list.
    this.sales.categories().subscribe({ next: categories => (this.categories = categories), error: () => undefined });
  }

  reloadResults(): void {
    this.searching = true;
    this.reloadResults$.next();
  }

  pickCategory(categoryId: number | null): void {
    this.categoryId = categoryId;
    this.reloadResults();
  }

  priceWithTax(product: Product): number {
    return withTax(product.sellingPrice, product.taxRate ?? this.settings?.taxRate ?? 0);
  }

  unitPrice(line: CartLine): number {
    return this.cart.unitPrice(line, this.settings?.taxRate ?? 0);
  }

  lineTotal(line: CartLine): number {
    return this.cart.lineTotal(line, this.settings?.taxRate ?? 0);
  }

  inCart(product: Product): number {
    return this.cart.lines.find(line => line.product.id === product.id)?.quantity ?? 0;
  }

  displayCustomer(value: SaleCustomer | string): string {
    return typeof value === 'object' ? value.name : value;
  }

  trackLine(_index: number, line: CartLine): number {
    return line.product.id;
  }

  trackProduct(_index: number, product: Product): number {
    return product.id;
  }

  /** F2 search, F4 discount on the ticket, F9 payment: the till works without the mouse. */
  @HostListener('document:keydown', ['$event'])
  onShortcut(event: KeyboardEvent): void {
    if (this.dialog.openDialogs.length) {
      return;
    }
    if (event.key === 'F2') {
      this.host.nativeElement.querySelector<HTMLInputElement>('.catalog-head input')?.focus();
    } else if (event.key === 'F4') {
      this.editTicketDiscount();
    } else if (event.key === 'F9') {
      this.checkout();
    } else {
      return;
    }
    event.preventDefault();
  }

  /** Enter adds the product whose barcode or reference was scanned or typed, or the only one found. */
  onEnter(): void {
    const term = this.search.value.trim();
    if (!term || this.locked) {
      return;
    }
    this.searchNote = null;
    // Asked again rather than read from the list: a scanner is faster than the search while typing.
    this.subscriptions.add(this.find(term, null).subscribe({
      next: found => {
        const lower = term.toLowerCase();
        const exact = found.find(product => product.barcode === term || product.reference.toLowerCase() === lower);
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
    if (this.locked) {
      return false;
    }
    this.searchNote = this.cart.add(product);
    this.errorMessage = null;
    return this.searchNote === null;
  }

  step(line: CartLine, delta: number): void {
    if (this.locked) {
      return;
    }
    this.cart.setQuantity(line, line.quantity + delta);
    this.errorMessage = null;
  }

  /** Quantity, discount or removal of a line, in a sheet with big buttons. */
  editLine(line: CartLine): void {
    if (this.locked || !this.settings) {
      return;
    }
    this.openEditor({
      title: line.product.name, price: this.priceWithTax(line.product), quantity: line.quantity,
      maxQuantity: line.product.quantity, discountRate: line.discountRate, maxDiscount: this.settings.maxDiscountRate
    }).subscribe(result => {
      if (result === 'remove') {
        this.cart.remove(line);
      } else {
        this.cart.setQuantity(line, result.quantity ?? line.quantity);
        line.discountRate = result.discountRate;
      }
      this.errorMessage = null;
    });
  }

  editTicketDiscount(): void {
    if (this.locked || !this.settings || this.cart.isEmpty) {
      return;
    }
    // The articles with tax, before the discount of the ticket (the stamp duty is never discounted).
    this.openEditor({
      title: 'Remise sur le ticket', price: this.cart.beforeTicketDiscount(this.settings),
      quantity: null, maxQuantity: 1, discountRate: this.cart.discountRate, maxDiscount: this.settings.maxDiscountRate
    }).subscribe(result => {
      if (result !== 'remove') {
        this.cart.discountRate = result.discountRate;
        this.errorMessage = null;
      }
    });
  }

  remove(line: CartLine): void {
    if (!this.locked) {
      this.cart.remove(line);
      this.errorMessage = null;
    }
  }

  clear(): void {
    this.cart.clear();
    this.customer.setValue('');
    this.errorMessage = null;
  }

  /** Opens the payment sheet; a lost answer is sent again as it was, without asking anything. */
  checkout(): void {
    if (this.pending) {
      this.send(this.pending);
      return;
    }
    if (!this.canCheckout || !this.settings) {
      return;
    }
    const total = this.totals.total;
    const payload = (tenders: SaleTender[]): SalePayload => ({
      requestId: this.requestId,
      customerId: this.selectedCustomer?.id ?? null,
      items: this.cart.items(),
      discountRate: this.cart.discountRate || null,
      tenders,
      expectedTotal: total
    });
    // Nothing to pay: no payment to take.
    if (total === 0) {
      this.send(payload([{ method: 'CASH', amount: 0, cashReceived: null }]));
      return;
    }
    this.dialog
      .open<TenderDialogComponent, TenderData, SaleTender[]>(TenderDialogComponent, {
        data: { total }, width: '440px', maxWidth: '96vw', autoFocus: 'dialog'
      })
      .afterClosed()
      .pipe(filter((tenders): tenders is SaleTender[] => !!tenders?.length))
      .subscribe(tenders => this.send(payload(tenders)));
  }

  /** The cashier checked that the uncertain sale is not recorded, and starts again from the cart. */
  unlock(): void {
    this.requestId = newRequestId();
    this.setPending(null);
    this.errorMessage = null;
  }

  private openEditor(data: LineEditorData) {
    return this.dialog
      .open<LineEditorDialogComponent, LineEditorData, LineEditorResult>(LineEditorDialogComponent, {
        data, width: '420px', maxWidth: '96vw'
      })
      .afterClosed()
      .pipe(filter((result): result is LineEditorResult => !!result));
  }

  private send(payload: SalePayload): void {
    this.selling = true;
    this.errorMessage = null;
    this.sales.sell(payload).subscribe({
      next: sale => this.sold(sale),
      error: (error: unknown) => this.refused(error, payload)
    });
  }

  private sold(sale: Sale): void {
    this.selling = false;
    this.requestId = newRequestId();
    this.setPending(null);
    this.clear();
    this.search.setValue('', { emitEvent: false });
    this.reloadResults();
    if (this.settings) {
      this.dialog.open<ReceiptDialogComponent, ReceiptData>(ReceiptDialogComponent, {
        data: { sale, settings: this.settings, justSold: true }, width: '420px', maxWidth: '96vw'
      });
    }
  }

  private refused(error: unknown, payload: SalePayload): void {
    this.selling = false;
    if (error instanceof HttpErrorResponse && (error.status === 0 || error.status >= 500)) {
      this.setPending(payload);
      return;
    }
    // Refused for sure: nothing was recorded, the cart can change.
    this.setPending(null);
    this.errorMessage = extractErrorMessage(error, 'La vente n\'a pas pu être enregistrée. Réessayez.');
    if (OUTDATED.includes(apiErrorCode(error) ?? '')) {
      this.refreshCart();
    }
  }

  private setPending(payload: SalePayload | null): void {
    this.pending = payload;
    payload ? this.customer.disable({ emitEvent: false }) : this.customer.enable({ emitEvent: false });
  }

  /** Reads the products again: new prices, quantities cut to the stock, products no longer sold removed. */
  private refreshCart(): void {
    const lines = this.cart.lines;
    this.subscriptions.add(forkJoin({
      settings: this.sales.settings(),
      products: forkJoin(lines.map(line => this.products.get(line.product.id)))
    }).subscribe({
      next: ({ settings, products }) => {
        this.settings = settings;
        this.cart.lines = lines
          .map((line, i) => ({ ...line, product: products[i], quantity: Math.min(line.quantity, products[i].quantity) }))
          .filter(line => line.quantity > 0 && line.product.status === 'ACTIVE');
        this.reloadResults();
      },
      error: () => undefined
    }));
  }

  private find(q: string, categoryId = this.categoryId) {
    return this.products.list({ q, categoryId, status: 'ACTIVE', lowStock: false, page: 0, size: RESULTS })
      .pipe(map(page => page.content));
  }
}
