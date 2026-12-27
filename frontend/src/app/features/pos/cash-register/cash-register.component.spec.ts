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
    taxRate: 19, stampDuty: 1, maxDiscountRate: 10, companyName: 'TechDistrib', companyAddress: null, companyPhone: null, companyTaxNumber: null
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
  let dialog: { open: jasmine.Spy; openDialogs: unknown[] };
  /** What the next dialog closes with: the payment sheet, the line editor. */
  let closesWith: unknown;
  let fixture: ComponentFixture<CashRegisterComponent>;
  let component: CashRegisterComponent;

  beforeEach(() => {
    sales = jasmine.createSpyObj<SaleService>('SaleService', ['settings', 'categories', 'customers', 'sell']);
    sales.settings.and.returnValue(of(settings));
    sales.categories.and.returnValue(of([{ id: 1, name: 'Épicerie' }, { id: 2, name: 'Boissons' }]));
    sales.sell.and.returnValue(of(sale));
    products = jasmine.createSpyObj<ProductService>('ProductService', ['list', 'get']);
    products.list.and.returnValue(of(page([product(), product({ id: 5, reference: 'HAR-1', name: 'Harissa', quantity: 0 })])));
    closesWith = undefined;
    dialog = { open: jasmine.createSpy('open').and.callFake(() => ({ afterClosed: () => of(closesWith) })), openDialogs: [] };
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

  /** Pays in one go, in cash, with this much handed over. */
  function payCash(received: number): void {
    closesWith = [{ method: 'CASH', amount: component.totals.total, cashReceived: received }];
    click('#checkout');
  }

  it('shows the prices with tax, and blocks a product out of stock', () => {
    const tiles = fixture.nativeElement.querySelectorAll('.tile');

    expect(tiles[0].textContent).toContain('11,900');
    expect(tiles[1].disabled).toBeTrue();
    expect(tiles[1].textContent).toContain('Rupture');
  });

  it('shows the products of the category touched', () => {
    click('.category:nth-child(2)');

    expect(products.list.calls.mostRecent().args[0]).toEqual(jasmine.objectContaining({ categoryId: 1, status: 'ACTIVE' }));
    expect(query('.category.active')?.textContent).toContain('Épicerie');
  });

  it('counts the units of a product already in the ticket on its tile', () => {
    click('.tile');
    click('.tile');

    expect(query('.tile .badge')?.textContent).toContain('2');
    expect(text()).toContain('2 article(s)');
  });

  it('takes the payment in a sheet, sells the ticket in one call, then shows the receipt', () => {
    click('.tile');
    click('.tile');
    expect(text()).toContain('Total24,800 TND');

    payCash(30);

    expect(dialog.open.calls.first().args[1].data).toEqual({ total: 24.8 });
    expect(sales.sell).toHaveBeenCalledOnceWith({
      requestId: jasmine.stringMatching(/^[0-9a-f-]{36}$/) as unknown as string, customerId: null,
      items: [{ productId: 4, quantity: 2, discountRate: null }], discountRate: null,
      tenders: [{ method: 'CASH', amount: 24.8, cashReceived: 30 }], expectedTotal: 24.8
    });
    expect(dialog.open.calls.mostRecent().args[1].data).toEqual({ sale, settings, justSold: true });
    expect(component.cart.isEmpty).toBeTrue();
  });

  it('sells nothing when the payment sheet is closed', () => {
    click('.tile');
    closesWith = undefined;
    click('#checkout');

    expect(sales.sell).not.toHaveBeenCalled();
    expect(component.cart.count).toBe(1);
  });

  it('sends the parts of a payment split between card and cash', () => {
    click('.tile');
    closesWith = [{ method: 'CARD', amount: 5, cashReceived: null }, { method: 'CASH', amount: 7.9, cashReceived: 10 }];
    click('#checkout');

    expect(sales.sell.calls.mostRecent().args[0].tenders).toEqual(closesWith as never);
  });

  it('uses another identifier for the next sale', () => {
    click('.tile');
    payCash(20);
    click('.tile');
    payCash(20);

    const [first, second] = sales.sell.calls.allArgs().map(([payload]) => payload.requestId);
    expect(first).not.toBe(second);
  });

  it('gives a discount on a line, and on the whole ticket', () => {
    click('.tile');
    click('.tile');
    closesWith = { quantity: 2, discountRate: 10 };
    click('.line');
    expect(dialog.open.calls.mostRecent().args[1].data).toEqual(jasmine.objectContaining({
      title: 'Huile d\'olive', price: 11.9, quantity: 2, maxQuantity: 5, maxDiscount: 10
    }));
    expect(query('.discount')?.textContent).toContain('10 %');

    closesWith = { quantity: null, discountRate: 5 };
    click('#ticket-discount');
    // 2 x 9.000 = 18.000, 5 % off: 17.100 + 19 % VAT + 1 stamp duty.
    expect(text()).toContain('Remise 5 %−0,900');
    expect(component.totals.total).toBe(21.349);

    payCash(30);
    expect(sales.sell.calls.mostRecent().args[0]).toEqual(jasmine.objectContaining({
      items: [{ productId: 4, quantity: 2, discountRate: 10 }], discountRate: 5, expectedTotal: 21.349
    }));
  });

  it('applies the VAT rate of each product', () => {
    component.add(product({ taxRate: 7 }));
    component.add(product({ id: 9, reference: 'PAIN', name: 'Pain', sellingPrice: 10, taxRate: 19 }));
    fixture.detectChanges();

    expect(text()).toContain('TVA 19 %1,900');
    expect(text()).toContain('TVA 7 %0,700');
    // 10.700 + 11.900 + 1.000 of stamp duty.
    expect(component.totals.total).toBe(23.6);
  });

  it('removes a line from its editor', () => {
    click('.tile');
    closesWith = 'remove';
    click('.line');

    expect(component.cart.isEmpty).toBeTrue();
  });

  it('never goes over the stock', () => {
    click('.tile');
    const line = component.cart.lines[0];
    for (let i = 0; i < 6; i++) {
      component.step(line, 1);
    }
    expect(line.quantity).toBe(5);
    fixture.detectChanges();
    expect(query('.more')?.disabled).toBeTrue();
    expect(component.add(product())).toBeFalse();
  });

  it('adds the barcode or the reference typed or scanned with Enter', () => {
    products.list.and.returnValue(of(page([product({ id: 8, reference: 'OIL-10' }), product({ barcode: '6191234567890' })])));
    component.search.setValue('6191234567890');
    component.onEnter();
    expect(component.cart.lines.map(line => line.product.id)).toEqual([4]);
    expect(component.search.value).toBe('');

    component.search.setValue('oil-10');
    component.onEnter();
    expect(component.cart.lines.map(line => line.product.id)).toEqual([8, 4]);

    component.search.setValue('oil');
    component.onEnter();
    expect(component.cart.lines.length).toBe(2);
    expect(component.searchNote).toContain('Plusieurs produits');
  });

  it('pays with F9 and gives a discount with F4', () => {
    click('.tile');
    closesWith = { quantity: null, discountRate: 5 };
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'F4' }));
    expect(component.cart.discountRate).toBe(5);

    payCash(20);
    sales.sell.calls.reset();
    click('.tile');
    closesWith = [{ method: 'CARD', amount: component.totals.total, cashReceived: null }];
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'F9' }));
    expect(sales.sell).toHaveBeenCalledTimes(1);
  });

  it('puts the sale in the name of a customer, only when picked in the list', fakeAsync(() => {
    sales.customers.and.returnValue(of([{ id: 3, name: 'Sami Trabelsi', company: 'Acme' }]));
    click('.tile');
    component.customer.setValue('sam');
    tick(250);
    fixture.detectChanges();
    expect(sales.customers).toHaveBeenCalledWith('sam');
    expect(query('#checkout')?.disabled).toBeTrue();

    component.customer.setValue(component.customerOptions[0]);
    tick(250);
    fixture.detectChanges();
    payCash(20);
    expect(sales.sell.calls.mostRecent().args[0].customerId).toBe(3);
    tick(250);
  }));

  it('brings the ticket up to date when a price changed', () => {
    sales.sell.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 409, error: { code: 'SALE_TOTAL_CHANGED', message: 'The total of the sale is 24.800, not 12.900' }
    })));
    products.get.and.returnValue(of(product({ sellingPrice: 20 })));
    click('.tile');

    payCash(20);

    expect(query('.action-error')?.textContent).toContain('Un prix a changé');
    expect(component.totals.total).toBe(24.8);
    expect(component.uncertain).toBeFalse();
  });

  it('sends the very same sale again after a lost answer, without asking the payment again', () => {
    sales.sell.and.returnValue(throwError(() => new HttpErrorResponse({ status: 0 })));
    click('.tile');
    payCash(20);

    expect(text()).toContain('peut-être déjà enregistrée');
    expect(component.add(product())).toBeFalse();
    expect(component.customer.disabled).toBeTrue();
    expect(query('.line')?.disabled).toBeTrue();

    const opened = dialog.open.calls.count();
    sales.sell.and.returnValue(of(sale));
    click('#checkout');
    expect(dialog.open.calls.count()).toBe(opened + 1); // the receipt only
    const [first, second] = sales.sell.calls.allArgs().map(([payload]) => payload);
    expect(second).toEqual(first);
    expect(component.uncertain).toBeFalse();
    expect(component.customer.enabled).toBeTrue();
  });

  it('starts a new sale from the same ticket once the cashier checked', () => {
    sales.sell.and.returnValue(throwError(() => new HttpErrorResponse({ status: 503 })));
    click('.tile');
    payCash(20);
    const first = sales.sell.calls.mostRecent().args[0].requestId;

    click('#unlock');
    expect(component.cart.count).toBe(1);
    payCash(20);

    expect(sales.sell.calls.mostRecent().args[0].requestId).not.toBe(first);
  });
});
