import { registerLocaleData } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { RouterTestingModule } from '@angular/router/testing';
import { of, throwError } from 'rxjs';

import { Page } from '../../../core/models/page.models';
import { Product } from '../../../core/models/product.models';
import { Sale, SaleSettings } from '../../../core/models/sale.models';
import { ProductService } from '../../../core/services/product.service';
import { SaleService } from '../../../core/services/sale.service';
import { SharedModule } from '../../../shared/shared.module';
import { CashRegisterComponent } from './cash-register.component';

registerLocaleData(localeFr);

describe('CashRegisterComponent', () => {
  const settings: SaleSettings = {
    taxRate: 19, stampDuty: 1, companyName: 'TechDistrib', companyAddress: null, companyPhone: null, companyTaxNumber: null
  };
  const product = (changes: Partial<Product> = {}): Product => ({
    id: 4, reference: 'OIL-1', name: 'Huile d\'olive', description: null, sellingPrice: 10, quantity: 5, minimumStock: 1,
    lowStock: false, categoryId: 1, categoryName: 'Épicerie', status: 'ACTIVE', version: 0, createdAt: '', updatedAt: '', ...changes
  });
  const page = (content: Product[]): Page<Product> =>
    ({ content, page: 0, size: 12, totalElements: content.length, totalPages: 1 });
  const sale = { id: 7, invoiceNumber: 'INV-1' } as Sale;

  let sales: jasmine.SpyObj<SaleService>;
  let products: jasmine.SpyObj<ProductService>;
  let dialog: { open: jasmine.Spy };
  let fixture: ComponentFixture<CashRegisterComponent>;
  let component: CashRegisterComponent;

  beforeEach(() => {
    sales = jasmine.createSpyObj<SaleService>('SaleService', ['settings', 'customers', 'sell']);
    sales.settings.and.returnValue(of(settings));
    sales.sell.and.returnValue(of(sale));
    products = jasmine.createSpyObj<ProductService>('ProductService', ['list', 'get']);
    products.list.and.returnValue(of(page([product(), product({ id: 5, reference: 'HAR-1', name: 'Harissa', quantity: 0 })])));
    dialog = { open: jasmine.createSpy('open') };
    TestBed.configureTestingModule({
      declarations: [CashRegisterComponent],
      imports: [SharedModule, NoopAnimationsModule, RouterTestingModule],
      providers: [
        { provide: SaleService, useValue: sales },
        { provide: ProductService, useValue: products },
        { provide: MatDialog, useValue: dialog },
        { provide: LOCALE_ID, useValue: 'fr' }
      ]
    });
    fixture = TestBed.createComponent(CashRegisterComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  const query = <T extends HTMLElement = HTMLButtonElement>(selector: string) =>
    fixture.nativeElement.querySelector(selector) as T | null;
  const text = () => (fixture.nativeElement.textContent as string).replace(/\s+/g, ' ');
  function click(selector: string): void {
    query(selector)?.click();
    fixture.detectChanges();
  }

  it('shows the prices with tax, and blocks a product out of stock', () => {
    const cards = fixture.nativeElement.querySelectorAll('.product');

    expect(cards[0].textContent).toContain('11,900');
    expect(cards[1].disabled).toBeTrue();
    expect(cards[1].textContent).toContain('Rupture');
  });

  it('sells the cart in one call, then shows the receipt and starts again', () => {
    click('.product');
    click('.product');
    component.cash.setValue(30);
    fixture.detectChanges();

    expect(text()).toContain('À payer24,800 TND');
    expect(text()).toContain('Monnaie à rendre5,200 TND');
    click('#sell');

    expect(sales.sell).toHaveBeenCalledOnceWith({
      requestId: jasmine.stringMatching(/^[0-9a-f-]{36}$/) as unknown as string, customerId: null,
      items: [{ productId: 4, quantity: 2 }], method: 'CASH', expectedTotal: 24.8, cashReceived: 30
    });
    expect(dialog.open.calls.mostRecent().args[1].data).toEqual({ sale, settings, justSold: true });
    expect(component.cart).toEqual([]);
    expect(component.cash.value).toBeNull();
  });

  it('uses another identifier for the next sale', () => {
    click('.product');
    click('#sell');
    click('.product');
    click('#sell');

    const [first, second] = sales.sell.calls.allArgs().map(([payload]) => payload.requestId);
    expect(first).not.toBe(second);
  });

  it('refuses too little cash, and forgets it for a card', () => {
    click('.product');
    component.cash.setValue(5);
    fixture.detectChanges();
    expect(text()).toContain('Il manque7,900 TND');
    expect(query('#sell')?.disabled).toBeTrue();

    click('#method-CARD');
    click('#sell');
    expect(sales.sell.calls.mostRecent().args[0]).toEqual(jasmine.objectContaining({ method: 'CARD', cashReceived: null }));
  });

  it('never goes over the stock', () => {
    click('.product');
    component.setQuantity(component.cart[0], '99');
    expect(component.cart[0].quantity).toBe(5);

    expect(component.add(product())).toBeFalse();
    component.setQuantity(component.cart[0], '');
    expect(component.cart[0].quantity).toBe(1);
  });

  it('adds the reference typed or scanned with Enter', () => {
    products.list.and.returnValue(of(page([product({ id: 8, reference: 'OIL-10' }), product()])));
    component.search.setValue('oil-1');
    component.onEnter();
    expect(component.cart.map(line => line.product.id)).toEqual([4]);
    expect(component.search.value).toBe('');

    component.search.setValue('oil');
    component.onEnter();
    expect(component.cart.length).toBe(1);
    expect(component.searchNote).toContain('Plusieurs produits');
  });

  it('puts the sale in the name of a customer, only when picked in the list', fakeAsync(() => {
    sales.customers.and.returnValue(of([{ id: 3, name: 'Sami Trabelsi', company: 'Acme' }]));
    click('.product');
    component.customer.setValue('sam');
    tick(250);
    expect(sales.customers).toHaveBeenCalledWith('sam');
    expect(component.canSell).toBeFalse();

    component.customer.setValue(component.customerOptions[0]);
    tick(250);
    component.sell();
    expect(sales.sell.calls.mostRecent().args[0].customerId).toBe(3);
    tick(250);
  }));

  it('brings the cart up to date when a price changed', () => {
    sales.sell.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 409, error: { code: 'SALE_TOTAL_CHANGED', message: 'The total of the sale is 24.800, not 12.900' }
    })));
    products.get.and.returnValue(of(product({ sellingPrice: 20 })));
    click('.product');

    click('#sell');

    expect(query('.action-error')?.textContent).toContain('Un prix a changé');
    expect(component.totals.total).toBe(24.8);
    expect(component.uncertain).toBeFalse();
  });

  it('sends the very same sale again after a lost answer, and lets nothing change meanwhile', () => {
    sales.sell.and.returnValue(throwError(() => new HttpErrorResponse({ status: 0 })));
    click('.product');
    click('#sell');

    expect(text()).toContain('peut-être déjà enregistrée');
    expect(component.add(product())).toBeFalse();
    expect(component.customer.disabled).toBeTrue();

    sales.sell.and.returnValue(of(sale));
    click('#sell');
    const [first, second] = sales.sell.calls.allArgs().map(([payload]) => payload);
    expect(second).toEqual(first);
    expect(component.uncertain).toBeFalse();
    expect(component.customer.enabled).toBeTrue();
  });

  it('starts a new sale from the same cart once the cashier checked', () => {
    sales.sell.and.returnValue(throwError(() => new HttpErrorResponse({ status: 503 })));
    click('.product');
    click('#sell');
    const first = sales.sell.calls.mostRecent().args[0].requestId;

    click('#unlock');
    expect(component.cart.length).toBe(1);
    click('#sell');

    expect(sales.sell.calls.mostRecent().args[0].requestId).not.toBe(first);
  });
});
