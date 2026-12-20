import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import {
  AbstractControl, FormArray, FormBuilder, FormControl, FormGroup, ValidationErrors, Validators
} from '@angular/forms';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, Router } from '@angular/router';
import {
  Observable, Subject, Subscription, catchError, debounceTime, distinctUntilChanged, filter, forkJoin, map, of,
  switchMap
} from 'rxjs';

import { Customer } from '../../../core/models/customer.models';
import { todayIso } from '../../../core/models/invoice.models';
import { MAX_ORDER_QUANTITY } from '../../../core/models/order.models';
import { Product } from '../../../core/models/product.models';
import { MAX_QUOTE_NOTES, Quote, QuotePayload } from '../../../core/models/quote.models';
import { CustomerService } from '../../../core/services/customer.service';
import { ProductService } from '../../../core/services/product.service';
import { QuoteService } from '../../../core/services/quote.service';
import { apiMessage, extractErrorMessage, apiErrorCode } from '../../../core/utils/http-error.util';
import { translateApiError } from '../../../core/utils/api-messages';
import { integer } from '../../../shared/validators';

/** A customer as chosen in the autocomplete (a quote only knows its id and name). */
export interface CustomerOption {
  id: number;
  name: string;
  detail: string | null;
}

/** While typing, the autocomplete holds the text; once an option is picked, the object. */
type CustomerValue = CustomerOption | string | null;
type ProductValue = Product | string | null;

type LineForm = FormGroup<{
  product: FormControl<ProductValue>;
  quantity: FormControl<number | null>;
}>;

function isPicked(control: AbstractControl): ValidationErrors | null {
  const value = control.value;
  if (value === null || value === '') {
    return null;
  }
  return typeof value === 'object' && 'id' in value ? null : { notPicked: true };
}

function asProduct(value: ProductValue): Product | null {
  return value !== null && typeof value === 'object' ? value : null;
}

/** The validity date cannot be before today (the issue date of a new quote). */
function notPast(control: AbstractControl): ValidationErrors | null {
  const value = control.value as string;
  return value && value < todayIso() ? { past: true } : null;
}

/** The API refuses a quote where a product appears twice. */
function uniqueProducts(array: AbstractControl): ValidationErrors | null {
  const ids = (array as FormArray<LineForm>).controls
    .map(line => asProduct(line.controls.product.value)?.id)
    .filter((id): id is number => id !== undefined);
  return new Set(ids).size === ids.length ? null : { duplicate: true };
}

@Component({
  selector: 'app-quote-form',
  templateUrl: './quote-form.component.html',
  styleUrls: ['./quote-form.component.scss']
})
/**
 * Quote: like an order, but without stock check (a quote may offer a product to be ordered from the
 * supplier), with a validity date and conditions printed on the PDF.
 */
export class QuoteFormComponent implements OnInit, OnDestroy {
  private readonly fb = inject(FormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly quotes = inject(QuoteService);
  private readonly customers = inject(CustomerService);
  private readonly products = inject(ProductService);
  private readonly snackBar = inject(MatSnackBar);
  private readonly subscriptions = new Subscription();
  private readonly productSearch$ = new Subject<{ line: number; term: string }>();

  readonly maxQuantity = MAX_ORDER_QUANTITY;
  readonly maxNotes = MAX_QUOTE_NOTES;
  readonly today = todayIso();

  quoteId: number | null = null;
  quote: Quote | null = null;
  /** Number of the quote this new one was copied from. */
  copiedFrom: string | null = null;
  loading = false;
  saving = false;
  loadError: string | null = null;
  errorMessage: string | null = null;
  customerOptions: CustomerOption[] = [];
  /** Product suggestions of each line, by line index. */
  productOptions: Product[][] = [];
  /** Error returned by the API for a given line, by line index. */
  lineErrors: Record<number, string> = {};

  readonly form = this.fb.group({
    customer: this.fb.control<CustomerValue>(null, [Validators.required, isPicked]),
    items: this.fb.array<LineForm>([], [Validators.required, uniqueProducts]),
    /** Empty: the API gives 30 days. */
    validUntil: this.fb.nonNullable.control('', [notPast]),
    notes: this.fb.nonNullable.control('', [Validators.maxLength(MAX_QUOTE_NOTES)])
  });

  get isEdit(): boolean {
    return this.quoteId !== null;
  }

  /** The customer picked in the list (not while the user is still typing). */
  get selectedCustomerId(): number | null {
    const value = this.form.controls.customer.value;
    return value !== null && typeof value === 'object' ? value.id : null;
  }

  get lines(): LineForm[] {
    return this.form.controls.items.controls;
  }

  /** Estimated total excluding tax, at the current selling prices (the API computes the real one). */
  get total(): number {
    return this.lines.reduce((sum, line) => sum + this.subtotal(line), 0);
  }

  ngOnInit(): void {
    this.watchCustomerSearch();
    this.watchProductSearch();

    const id = this.route.snapshot.paramMap.get('id');
    if (id === null) {
      const copied = Number(this.route.snapshot.queryParamMap.get('copy'));
      if (Number.isInteger(copied) && copied > 0) {
        this.load(copied, true);
      } else {
        this.addLine();
      }
      return;
    }
    const parsed = Number(id);
    if (!Number.isInteger(parsed) || parsed <= 0) {
      this.loadError = 'Devis introuvable.';
      return;
    }
    this.quoteId = parsed;
    this.load(parsed);
  }

  ngOnDestroy(): void {
    this.subscriptions.unsubscribe();
  }

  displayCustomer(value: CustomerValue): string {
    return value !== null && typeof value === 'object' ? value.name : value ?? '';
  }

  displayProduct(value: ProductValue): string {
    return value !== null && typeof value === 'object' ? `${value.name} (${value.reference})` : value ?? '';
  }

  product(line: LineForm): Product | null {
    return asProduct(line.controls.product.value);
  }

  subtotal(line: LineForm): number {
    const product = this.product(line);
    return product ? product.sellingPrice * (Number(line.controls.quantity.value) || 0) : 0;
  }

  /** More than the current stock: only a warning, the stock is checked when the quote becomes an order. */
  isShort(line: LineForm): boolean {
    const product = this.product(line);
    return product !== null && (Number(line.controls.quantity.value) || 0) > product.quantity;
  }

  isDuplicate(index: number): boolean {
    const id = this.product(this.lines[index])?.id;
    return id !== undefined && this.lines.some((line, i) => i !== index && this.product(line)?.id === id);
  }

  addLine(product: Product | null = null, quantity: number | null = 1): void {
    this.form.controls.items.push(this.fb.group({
      product: this.fb.control<ProductValue>(product, [Validators.required, isPicked]),
      quantity: this.fb.control<number | null>(quantity, [
        Validators.required, Validators.min(1), Validators.max(MAX_ORDER_QUANTITY), integer
      ])
    }));
    this.productOptions.push([]);
  }

  removeLine(index: number): void {
    this.form.controls.items.removeAt(index);
    this.productOptions.splice(index, 1);
    this.lineErrors = {};
  }

  onProductInput(index: number, term: string): void {
    delete this.lineErrors[index];
    this.productSearch$.next({ line: index, term });
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const customer = this.form.controls.customer.value as CustomerOption;
    const { validUntil, notes } = this.form.getRawValue();
    const payload: QuotePayload = {
      customerId: customer.id,
      validUntil: validUntil || null,
      notes: notes.trim() || null,
      items: this.lines.map(line => ({
        productId: (this.product(line) as Product).id,
        quantity: Number(line.controls.quantity.value)
      }))
    };

    this.saving = true;
    this.errorMessage = null;
    this.lineErrors = {};
    const request$ = this.quoteId === null ? this.quotes.create(payload) : this.quotes.update(this.quoteId, payload);

    request$.subscribe({
      next: quote => {
        this.snackBar.open(
          this.isEdit ? `Devis ${quote.quoteNumber} mis à jour.` : `Devis ${quote.quoteNumber} créé en brouillon.`,
          'OK', { duration: 4000 });
        this.router.navigate(['/quotes', quote.id]);
      },
      error: (error: unknown) => {
        this.saving = false;
        this.showError(error);
      }
    });
  }

  /** @param copy prepares a new quote with the customer, lines and conditions of this one, at today's prices */
  private load(id: number, copy = false): void {
    this.loading = true;
    this.quotes.get(id).pipe(
      switchMap(quote => {
        // The lines are shown with the current price of their products: saving prices them again.
        const products$: Observable<Product[]> = quote.items.length
          ? forkJoin(quote.items.map(item => this.products.get(item.productId)))
          : of([]);
        return products$.pipe(map(products => ({ quote, products })));
      })
    ).subscribe({
      next: ({ quote, products }) => {
        if (copy) {
          this.copiedFrom = quote.quoteNumber;
          this.form.controls.customer.setValue({ id: quote.customerId, name: quote.customerName, detail: null });
          this.form.controls.notes.setValue(quote.notes ?? '');
          quote.items.forEach((item, i) => this.addLine(products[i], item.quantity));
          this.loading = false;
          return;
        }
        this.quote = quote;
        if (quote.status !== 'DRAFT') {
          this.loadError = `Le devis ${quote.quoteNumber} n'est plus un brouillon : il ne peut plus être modifié.`;
          this.loading = false;
          return;
        }
        this.form.controls.customer.setValue({ id: quote.customerId, name: quote.customerName, detail: null });
        this.form.patchValue({ validUntil: quote.validUntil, notes: quote.notes ?? '' });
        // An already passed date is left as it is: only a new date has to be in the future.
        this.form.controls.validUntil.setValidators(value => value.value && value.value < quote.issueDate
          ? { past: true } : null);
        this.form.controls.validUntil.updateValueAndValidity();
        quote.items.forEach((item, i) => this.addLine(products[i], item.quantity));
        this.loading = false;
      },
      error: (error: unknown) => {
        this.loading = false;
        this.loadError = error instanceof HttpErrorResponse && error.status === 404
          ? 'Devis introuvable.'
          : extractErrorMessage(error, 'Impossible de charger le devis.');
      }
    });
  }

  private watchCustomerSearch(): void {
    this.subscriptions.add(
      this.form.controls.customer.valueChanges.pipe(
        filter((value): value is string => typeof value === 'string'),
        debounceTime(300),
        distinctUntilChanged(),
        switchMap(term => this.customers.list({ q: term, status: 'ACTIVE', page: 0, size: 8 }).pipe(
          map(page => page.content.map(customer => this.toCustomerOption(customer))),
          catchError(() => of<CustomerOption[]>([]))
        ))
      ).subscribe(options => (this.customerOptions = options))
    );
  }

  private watchProductSearch(): void {
    this.subscriptions.add(
      this.productSearch$.pipe(
        debounceTime(300),
        switchMap(({ line, term }) => this.products.list({
          q: term, categoryId: null, status: 'ACTIVE', lowStock: false, page: 0, size: 8
        }).pipe(
          map(page => ({ line, options: page.content })),
          catchError(() => of({ line, options: [] as Product[] }))
        ))
      ).subscribe(({ line, options }) => (this.productOptions[line] = options))
    );
  }

  private toCustomerOption(customer: Customer): CustomerOption {
    return { id: customer.id, name: `${customer.firstName} ${customer.lastName}`, detail: customer.company ?? customer.email };
  }

  /** A refused customer or product line is shown where it belongs; anything else above the buttons. */
  private showError(error: unknown): void {
    const message = apiMessage(error);
    const code = apiErrorCode(error);
    const translated = translateApiError(code, message);

    if (code === 'CUSTOMER_INACTIVE' || /^Customer not found/.test(message)) {
      this.form.controls.customer.setErrors({ unavailable: true });
      this.form.controls.customer.markAsTouched();
      return;
    }
    if (code === 'QUOTE_VALIDITY_BEFORE_ISSUE_DATE') {
      this.form.controls.validUntil.setErrors({ past: true });
      this.form.controls.validUntil.markAsTouched();
      return;
    }

    const reference = /^Product is inactive: ([^:]+)/.exec(message)?.[1]?.trim();
    const productId = Number(/^Product not found with id (\d+)$/.exec(message)?.[1]);
    const index = this.lines.findIndex(line => {
      const product = this.product(line);
      return product !== null && (product.reference === reference || product.id === productId);
    });
    if (index >= 0) {
      this.lineErrors = { [index]: translated ?? 'Ce produit ne peut pas être proposé.' };
      return;
    }

    this.errorMessage = extractErrorMessage(error, 'Enregistrement impossible. Réessayez plus tard.');
  }
}
