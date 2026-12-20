import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { RouterTestingModule } from '@angular/router/testing';
import { of, throwError } from 'rxjs';

import { Customer, CustomerRisk } from '../../../core/models/customer.models';
import { Page } from '../../../core/models/page.models';
import { Product } from '../../../core/models/product.models';
import { Quote } from '../../../core/models/quote.models';
import { CustomerService } from '../../../core/services/customer.service';
import { ProductService } from '../../../core/services/product.service';
import { QuoteService } from '../../../core/services/quote.service';
import { SharedModule } from '../../../shared/shared.module';
import { CustomerOption, QuoteFormComponent } from './quote-form.component';

describe('QuoteFormComponent', () => {
  const product = (id: number, changes: Partial<Product> = {}): Product => ({
    id, reference: `REF-${id}`, name: `Produit ${id}`, description: null, purchasePrice: 50, sellingPrice: 100,
    quantity: 10, minimumStock: 1, lowStock: false, categoryId: 1, categoryName: 'Informatique', status: 'ACTIVE',
    version: 0, createdAt: '2026-01-01T00:00:00Z', updatedAt: '2026-01-01T00:00:00Z', ...changes
  });
  const customer: Customer = {
    id: 3, firstName: 'Sami', lastName: 'Trabelsi', email: 'sami@mail.tn', phone: null, address: null,
    company: 'Acme', taxNumber: null, status: 'ACTIVE', creditLimit: null, createdAt: '2026-01-01T00:00:00Z', updatedAt: '2026-01-01T00:00:00Z'
  };
  const sami: CustomerOption = { id: 3, name: 'Sami Trabelsi', detail: 'Acme' };
  const quote = (changes: Partial<Quote> = {}): Quote => ({
    id: 7, quoteNumber: 'DEV-2026-00007', customerId: 3, customerName: 'Sami Trabelsi',
    issueDate: '2026-11-01', validUntil: '2099-12-01', status: 'DRAFT', totalAmount: 300, taxRate: 19, taxAmount: 57,
    totalWithTax: 357, notes: 'Livraison sous 10 jours.', orderId: null, orderNumber: null,
    createdBy: 'employee@techdistrib.tn', createdAt: '2026-11-01T09:30:00Z', updatedAt: '2026-11-01T09:30:00Z',
    items: [{ id: 1, productId: 1, productReference: 'REF-1', productName: 'Produit 1', quantity: 3, unitPrice: 100, subtotal: 300 }],
    ...changes
  });
  const page = <T>(content: T[]): Page<T> => ({ content, page: 0, size: 8, totalElements: content.length, totalPages: 1 });

  let quotes: jasmine.SpyObj<QuoteService>;
  let customers: jasmine.SpyObj<CustomerService>;
  let products: jasmine.SpyObj<ProductService>;
  let router: Router;
  let snackBar: { open: jasmine.Spy };

  function create(id?: string, query: Record<string, string> = {}): ComponentFixture<QuoteFormComponent> {
    TestBed.configureTestingModule({
      declarations: [QuoteFormComponent],
      imports: [SharedModule, NoopAnimationsModule, RouterTestingModule],
      providers: [
        { provide: QuoteService, useValue: quotes },
        { provide: CustomerService, useValue: customers },
        { provide: ProductService, useValue: products },
        { provide: MatSnackBar, useValue: snackBar },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap(id ? { id } : {}), queryParamMap: convertToParamMap(query) } } }
      ]
    });
    router = TestBed.inject(Router);
    spyOn(router, 'navigate').and.resolveTo(true);
    const fixture = TestBed.createComponent(QuoteFormComponent);
    fixture.detectChanges();
    return fixture;
  }

  const conflict = (message: string, code: string) =>
    throwError(() => new HttpErrorResponse({ status: 409, error: { message, code } }));

  beforeEach(() => {
    quotes = jasmine.createSpyObj<QuoteService>('QuoteService',
      ['list', 'get', 'create', 'update', 'changeStatus', 'convert', 'downloadPdf']);
    customers = jasmine.createSpyObj<CustomerService>('CustomerService', ['list', 'risk']);
    customers.risk.and.returnValue(of({ customerId: 3, level: 'NEW', score: null, openInvoices: 0, outstanding: null, overdueInvoices: 0, overdueAmount: null, maxDaysLate: 0, paidInvoices: 0, onTimeRate: null, averageDaysLate: null, creditLimit: null, availableCredit: null, creditExceeded: false } as CustomerRisk));
    customers.list.and.returnValue(of(page([customer])));
    products = jasmine.createSpyObj<ProductService>('ProductService', ['list', 'get']);
    products.list.and.returnValue(of(page([product(1), product(2)])));
    products.get.and.callFake(id => of(product(id)));
    snackBar = { open: jasmine.createSpy('open') };
  });

  it('does not call the API while the quote is incomplete', () => {
    const fixture = create();

    fixture.componentInstance.submit();
    fixture.detectChanges();

    expect(quotes.create).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Le client est obligatoire.');
  });

  it('creates a draft with its lines, validity date and conditions, then opens it', () => {
    quotes.create.and.returnValue(of(quote({ id: 8, quoteNumber: 'DEV-2026-00008' })));
    const component = create().componentInstance;
    component.form.controls.customer.setValue(sami);
    component.lines[0].setValue({ product: product(1), quantity: 2 });
    component.addLine(product(2, { sellingPrice: 49.5 }), 1);
    component.form.patchValue({ validUntil: '2099-01-31', notes: '  Garantie 1 an.  ' });

    expect(component.total).toBe(249.5);
    component.submit();

    expect(quotes.create).toHaveBeenCalledWith({
      customerId: 3, validUntil: '2099-01-31', notes: 'Garantie 1 an.',
      items: [{ productId: 1, quantity: 2 }, { productId: 2, quantity: 1 }]
    });
    expect(snackBar.open).toHaveBeenCalledWith('Devis DEV-2026-00008 créé en brouillon.', 'OK', jasmine.any(Object));
    expect(router.navigate).toHaveBeenCalledWith(['/quotes', 8]);
  });

  it('prepares a copy of any quote, saved as a new one', () => {
    quotes.get.and.returnValue(of(quote({ status: 'REJECTED' })));
    quotes.create.and.returnValue(of(quote({ id: 8 })));
    const fixture = create(undefined, { copy: '7' });
    expect(fixture.nativeElement.querySelector('.copied').textContent).toContain('DEV-2026-00007');

    fixture.componentInstance.submit();

    expect(quotes.update).not.toHaveBeenCalled();
    expect(quotes.create).toHaveBeenCalledWith({
      customerId: 3, validUntil: null, notes: 'Livraison sous 10 jours.', items: [{ productId: 1, quantity: 3 }]
    });
  });

  it('leaves the validity date and the conditions to the API when they are empty', () => {
    quotes.create.and.returnValue(of(quote()));
    const component = create().componentInstance;
    component.form.controls.customer.setValue(sami);
    component.lines[0].setValue({ product: product(1), quantity: 1 });

    component.submit();

    expect(quotes.create).toHaveBeenCalledWith(jasmine.objectContaining({ validUntil: null, notes: null }));
  });

  it('accepts more than the stock, with a warning only', () => {
    quotes.create.and.returnValue(of(quote()));
    const fixture = create();
    const component = fixture.componentInstance;
    component.form.controls.customer.setValue(sami);
    component.lines[0].setValue({ product: product(1, { quantity: 0 }), quantity: 5 });
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Le devis reste possible');
    component.submit();

    expect(quotes.create).toHaveBeenCalled();
  });

  it('refuses a validity date in the past', () => {
    const component = create().componentInstance;

    component.form.controls.validUntil.setValue('2020-01-01');

    expect(component.form.controls.validUntil.hasError('past')).toBeTrue();
  });

  it('shows under the date a validity refused by the API', () => {
    quotes.create.and.returnValue(conflict('The validity date cannot be before the issue date: 2026-11-20',
      'QUOTE_VALIDITY_BEFORE_ISSUE_DATE'));
    const component = create().componentInstance;
    component.form.controls.customer.setValue(sami);
    component.lines[0].setValue({ product: product(1), quantity: 1 });

    component.submit();

    expect(component.form.controls.validUntil.hasError('past')).toBeTrue();
    expect(component.saving).toBeFalse();
  });

  it('loads a draft to modify it and saves it in place', () => {
    quotes.get.and.returnValue(of(quote()));
    quotes.update.and.returnValue(of(quote()));
    const component = create('7').componentInstance;

    expect(component.isEdit).toBeTrue();
    expect(component.form.controls.customer.value).toEqual({ id: 3, name: 'Sami Trabelsi', detail: null });
    expect(component.form.controls.notes.value).toBe('Livraison sous 10 jours.');
    expect(component.lines[0].controls.quantity.value).toBe(3);

    component.submit();

    expect(quotes.update).toHaveBeenCalledWith(7, jasmine.objectContaining({ validUntil: '2099-12-01' }));
    expect(router.navigate).toHaveBeenCalledWith(['/quotes', 7]);
  });

  it('refuses to modify a quote that was sent', () => {
    quotes.get.and.returnValue(of(quote({ status: 'SENT' })));

    const component = create('7').componentInstance;

    expect(component.loadError).toContain('n\'est plus un brouillon');
  });
});
