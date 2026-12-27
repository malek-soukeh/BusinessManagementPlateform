import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { AbstractControl, FormArray, FormControl, FormGroup, ValidationErrors, Validators } from '@angular/forms';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, Router } from '@angular/router';
import { Observable, Subject, Subscription, catchError, debounceTime, forkJoin, map, of, switchMap } from 'rxjs';

import { toMillimes } from '../../../core/models/payment.models';
import { Product } from '../../../core/models/product.models';
import { PurchaseOrderPayload, Supplier, parseWantedProducts } from '../../../core/models/purchase.models';
import { ProductService } from '../../../core/services/product.service';
import { PurchaseOrderService } from '../../../core/services/purchase-order.service';
import { SupplierService } from '../../../core/services/supplier.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';
import { integer, maxDecimals } from '../../../shared/validators';

type Line = FormGroup<{
  product: FormControl<Product | string | null>;
  quantity: FormControl<number | null>;
  unitCost: FormControl<number | null>;
}>;

/** A value typed but not picked in the list. */
function picked(control: AbstractControl): ValidationErrors | null {
  return typeof control.value === 'string' && control.value.trim() !== '' ? { notPicked: true } : null;
}

/** A purchase order in draft: the supplier, the products and the cost agreed for each. */
@Component({
  selector: 'app-purchase-form',
  templateUrl: './purchase-form.component.html',
  styleUrls: ['./purchase-form.component.scss']
})
export class PurchaseFormComponent implements OnInit, OnDestroy {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly purchases = inject(PurchaseOrderService);
  private readonly suppliers = inject(SupplierService);
  private readonly products = inject(ProductService);
  private readonly snackBar = inject(MatSnackBar);
  private readonly subscriptions = new Subscription();
  private readonly productSearch$ = new Subject<{ index: number; q: string }>();

  orderId: number | null = null;
  orderNumber: string | null = null;
  loading = false;
  saving = false;
  loadError: string | null = null;
  errorMessage: string | null = null;
  supplierOptions: Supplier[] = [];
  productOptions: Product[][] = [];

  readonly form = new FormGroup({
    supplier: new FormControl<Supplier | string | null>(null, [Validators.required, picked]),
    expectedDate: new FormControl<string | null>(null),
    notes: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(1000)] }),
    items: new FormArray<Line>([])
  });

  get isEdit(): boolean {
    return this.orderId !== null;
  }

  get lines(): Line[] {
    return this.form.controls.items.controls;
  }

  get total(): number {
    return this.lines.reduce((sum, line) => sum + toMillimes(this.subtotal(line)), 0) / 1000;
  }

  ngOnInit(): void {
    this.subscriptions.add(this.form.controls.supplier.valueChanges.pipe(
      debounceTime(250),
      switchMap(value => typeof value === 'string'
        ? this.suppliers.list({ q: value, active: true, page: 0, size: 10 }).pipe(map(page => page.content), catchError(() => of([])))
        : of(this.supplierOptions))
    ).subscribe(options => (this.supplierOptions = options)));

    this.subscriptions.add(this.productSearch$.pipe(
      debounceTime(250),
      switchMap(({ index, q }) => this.products.list({ q, categoryId: null, status: 'ACTIVE', lowStock: false, page: 0, size: 10 })
        .pipe(map(page => ({ index, options: page.content })), catchError(() => of({ index, options: [] as Product[] }))))
    ).subscribe(({ index, options }) => (this.productOptions[index] = options)));

    const id = this.route.snapshot.paramMap.get('id');
    if (id !== null) {
      this.load(Number(id));
      return;
    }
    const query = this.route.snapshot.queryParamMap;
    const wanted = parseWantedProducts(query.get('products'));
    const supplierId = Number(query.get('supplier'));
    if (!wanted.length && !(supplierId > 0)) {
      this.addLine();
      return;
    }
    this.loading = true;
    forkJoin({
      supplier: supplierId > 0 ? this.suppliers.get(supplierId).pipe(catchError(() => of(null))) : of(null),
      products: wanted.length
        ? forkJoin(wanted.map(line => this.products.get(line.productId).pipe(catchError(() => of(null))))) : of([])
    }).subscribe(({ supplier, products }) => {
      this.loading = false;
      if (supplier?.active) {
        this.form.controls.supplier.setValue(supplier, { emitEvent: false });
      }
      products.forEach((product, i) => product && this.addLine(product, wanted[i].quantity, product.purchasePrice ?? null));
      if (!this.lines.length) {
        this.addLine();
      }
    });
  }

  ngOnDestroy(): void {
    this.subscriptions.unsubscribe();
  }

  displaySupplier(value: Supplier | string | null): string {
    return value && typeof value === 'object' ? value.name : value ?? '';
  }

  displayProduct(value: Product | string | null): string {
    return value && typeof value === 'object' ? `${value.name} (${value.reference})` : value ?? '';
  }

  product(line: Line): Product | null {
    const value = line.controls.product.value;
    return value && typeof value === 'object' ? value : null;
  }

  subtotal(line: Line): number {
    const { quantity, unitCost } = line.getRawValue();
    return Math.round(toMillimes(Number(unitCost) || 0) * (Number(quantity) || 0)) / 1000;
  }

  isDuplicate(index: number): boolean {
    const id = this.product(this.lines[index])?.id;
    return id !== undefined && this.lines.findIndex(line => this.product(line)?.id === id) !== index;
  }

  onProductInput(index: number, q: string): void {
    this.productSearch$.next({ index, q });
  }

  /** The cost proposed is the current purchase price of the product. */
  onProductPicked(line: Line): void {
    const product = this.product(line);
    if (product && line.controls.unitCost.value === null && product.purchasePrice !== undefined) {
      line.controls.unitCost.setValue(product.purchasePrice);
    }
  }

  addLine(product: Product | null = null, quantity: number | null = 1, unitCost: number | null = null): void {
    this.form.controls.items.push(new FormGroup({
      product: new FormControl<Product | string | null>(product, [Validators.required, picked]),
      quantity: new FormControl<number | null>(quantity, [Validators.required, Validators.min(1), Validators.max(1_000_000), integer]),
      unitCost: new FormControl<number | null>(unitCost, [Validators.required, Validators.min(0), maxDecimals(3)])
    }));
    this.productOptions.push([]);
  }

  removeLine(index: number): void {
    this.form.controls.items.removeAt(index);
    this.productOptions.splice(index, 1);
  }

  submit(): void {
    const duplicate = this.lines.some((_line, i) => this.isDuplicate(i));
    if (this.form.invalid || duplicate || this.saving) {
      this.form.markAllAsTouched();
      return;
    }
    const value = this.form.getRawValue();
    const payload: PurchaseOrderPayload = {
      supplierId: (value.supplier as Supplier).id,
      expectedDate: value.expectedDate || null,
      notes: value.notes.trim() || null,
      items: this.lines.map(line => ({
        productId: (this.product(line) as Product).id,
        quantity: Number(line.controls.quantity.value),
        unitCost: Number(line.controls.unitCost.value)
      }))
    };
    this.saving = true;
    this.errorMessage = null;
    const request$: Observable<{ id: number }> = this.orderId === null
      ? this.purchases.create(payload) : this.purchases.update(this.orderId, payload);
    request$.subscribe({
      next: order => {
        this.saving = false;
        this.snackBar.open(this.isEdit ? 'Bon de commande enregistré.' : 'Bon de commande créé en brouillon.', 'OK', { duration: 4000 });
        void this.router.navigate(['/purchases', order.id]);
      },
      error: (error: unknown) => {
        this.saving = false;
        this.errorMessage = extractErrorMessage(error, 'Enregistrement impossible. Réessayez plus tard.');
      }
    });
  }

  private load(id: number): void {
    this.orderId = id;
    this.loading = true;
    this.purchases.get(id).pipe(
      switchMap(order => forkJoin({
        order: of(order),
        products: forkJoin(order.items.map(item => this.products.get(item.productId)))
      }))
    ).subscribe({
      next: ({ order, products }) => {
        this.loading = false;
        if (order.status !== 'DRAFT') {
          this.loadError = 'Seul un brouillon peut être modifié : le fournisseur a déjà ce bon de commande.';
          return;
        }
        this.orderNumber = order.orderNumber;
        this.form.patchValue({ expectedDate: order.expectedDate, notes: order.notes ?? '' });
        this.form.controls.supplier.setValue({ id: order.supplierId, name: order.supplierName } as Supplier, { emitEvent: false });
        order.items.forEach((item, i) => this.addLine(products[i], item.quantity, item.unitCost));
      },
      error: (error: unknown) => {
        this.loading = false;
        this.loadError = extractErrorMessage(error, 'Bon de commande introuvable.');
      }
    });
  }
}
