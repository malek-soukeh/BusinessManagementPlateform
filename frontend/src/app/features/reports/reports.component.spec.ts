import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { RouterTestingModule } from '@angular/router/testing';
import { NgChartsModule } from 'ng2-charts';
import { BehaviorSubject, of, throwError } from 'rxjs';

import {
  CustomerSales, OrdersByStatus, ProductSales, SalesReport, StockAlerts
} from '../../core/models/report.models';
import { ReportService } from '../../core/services/report.service';
import { ThemeService } from '../../core/services/theme.service';
import { SharedModule } from '../../shared/shared.module';
import { defaultPeriod } from './report-period';
import { ReportsComponent } from './reports.component';

describe('ReportsComponent', () => {
  const salesReport: SalesReport = {
    granularity: 'DAY',
    from: '2026-10-02',
    to: '2026-10-31',
    points: [{ period: '2026-10-02', invoiceCount: 2, total: 6189.19 }],
    invoiceCount: 2,
    totalSales: 6189.19
  };
  const product = (id: number, name: string, quantitySold: number): ProductSales =>
    ({ productId: id, reference: `REF-${id}`, name, quantitySold, amountHt: 100 });
  const customers: CustomerSales[] = [
    { customerId: 1, customerName: 'Ahmed Ben Ali', company: 'Ben Ali SARL', invoiceCount: 2, total: 6189.19 }
  ];
  const alerts: StockAlerts = {
    outOfStock: [{ productId: 7, reference: 'REF-7', name: 'Clavier Logitech', quantity: 0, minimumStock: 5 }],
    lowStock: [{ productId: 8, reference: 'REF-8', name: 'Écran Samsung', quantity: 2, minimumStock: 5 }]
  };
  const orders: OrdersByStatus = {
    counts: { PENDING: 1, CONFIRMED: 3, SHIPPED: 0, DELIVERED: 2, CANCELLED: 6 },
    total: 12
  };

  let reports: jasmine.SpyObj<ReportService>;

  function create(): ComponentFixture<ReportsComponent> {
    reports = jasmine.createSpyObj<ReportService>('ReportService', [
      'sales', 'salesByProduct', 'salesByCustomer', 'vat', 'bestSellers', 'leastSold', 'stockAlerts', 'ordersByStatus'
    ]);
    reports.sales.and.returnValue(of(salesReport));
    reports.salesByProduct.and.returnValue(of([product(1, 'Laptop Dell', 4)]));
    reports.salesByCustomer.and.returnValue(of(customers));
    reports.vat.and.returnValue(of({
      from: '2026-10-02', to: '2026-10-31', taxable: 300, taxAmount: 31.5,
      rates: [
        { rate: 19, invoicedTaxable: 150, invoicedTax: 28.5, creditedTaxable: 0, creditedTax: 0, taxable: 150, taxAmount: 28.5 },
        { rate: 7, invoicedTaxable: 200, invoicedTax: 14, creditedTaxable: 50, creditedTax: 3.5, taxable: 150, taxAmount: 10.5 }
      ]
    }));
    reports.bestSellers.and.returnValue(of([product(1, 'Laptop Dell', 4), product(2, 'Souris', 3)]));
    reports.leastSold.and.returnValue(of([product(3, 'Câble HDMI', 0)]));
    reports.stockAlerts.and.returnValue(of(alerts));
    reports.ordersByStatus.and.returnValue(of(orders));

    TestBed.configureTestingModule({
      declarations: [ReportsComponent],
      imports: [SharedModule, NgChartsModule, NoopAnimationsModule, RouterTestingModule],
      providers: [
        { provide: ReportService, useValue: reports },
        { provide: ThemeService, useValue: { mode$: new BehaviorSubject('light') } }
      ]
    });
    const fixture = TestBed.createComponent(ReportsComponent);
    fixture.detectChanges();
    return fixture;
  }

  const text = (fixture: ComponentFixture<ReportsComponent>, selector = ':scope') =>
    ((fixture.nativeElement as HTMLElement).querySelector(selector)?.textContent ?? '').replace(/\s+/g, ' ');

  /** Text of every element that matches: the elements are not separated by spaces in the page. */
  const texts = (fixture: ComponentFixture<ReportsComponent>, selector: string): string[] =>
    Array.from((fixture.nativeElement as HTMLElement).querySelectorAll(selector))
      .map(element => (element.textContent ?? '').replace(/\s+/g, ' ').trim());

  it('loads every block for the 30 last days', () => {
    create();
    const period = defaultPeriod('DAY');

    expect(reports.sales).toHaveBeenCalledOnceWith('DAY', period);
    expect(reports.salesByProduct).toHaveBeenCalledOnceWith(period);
    expect(reports.salesByCustomer).toHaveBeenCalledOnceWith(period);
    expect(reports.bestSellers).toHaveBeenCalledOnceWith(period);
    expect(reports.leastSold).toHaveBeenCalledOnceWith(period);
    expect(reports.stockAlerts).toHaveBeenCalledTimes(1);
    expect(reports.ordersByStatus).toHaveBeenCalledTimes(1);
  });

  it('shows the totals of the period', () => {
    const fixture = create();

    // The three indicators: sales, number of invoices, average invoice.
    expect(texts(fixture, '.kpi-value')).toEqual(['6,189.190 TND', '2', '3,094.595 TND']);
    expect(texts(fixture, '.kpi-label')).toEqual(['Ventes TTC', 'Factures émises', 'Facture moyenne']);
    expect(fixture.componentInstance.salesChart).not.toBeNull();
    expect(fixture.nativeElement.querySelector('#sales-panel canvas')).not.toBeNull();
  });

  it('says so when no invoice was issued in the period', () => {
    const fixture = create();
    reports.sales.and.returnValue(of({ ...salesReport, points: [], invoiceCount: 0, totalSales: 0 }));

    fixture.componentInstance.refresh();
    fixture.detectChanges();

    expect(text(fixture, '#sales-panel')).toContain('Aucune facture émise sur cette période.');
    expect(fixture.nativeElement.querySelector('#sales-panel canvas')).toBeNull();
    expect(texts(fixture, '.kpi-value')).toEqual(['0.000 TND', '0', '—']);
  });

  it('lists the sales per product and per customer', () => {
    const fixture = create();

    expect(text(fixture, '#product-sales')).toContain('Laptop Dell');
    expect(text(fixture, '#product-sales')).toContain('REF-1');
    expect(text(fixture, '#customer-sales')).toContain('Ahmed Ben Ali');
    expect(text(fixture, '#customer-sales')).toContain('Ben Ali SARL');
  });

  it('shows the VAT to declare by rate, less the credit notes', () => {
    const fixture = create();
    const vat = text(fixture, '#vat-report');

    expect(reports.vat).toHaveBeenCalled();
    for (const part of ['19 %', '28.500', '7 %', '−3.500', '10.500', 'Total', '31.500']) {
      expect(vat).toContain(part);
    }
  });

  it('ranks the best and the least sold products', () => {
    const fixture = create();

    expect(texts(fixture, '#best-sellers .rank-index')).toEqual(['1', '2']);
    expect(texts(fixture, '#best-sellers .rank-title')).toEqual(['Laptop Dell', 'Souris']);
    expect(texts(fixture, '#least-sold .rank-title')).toEqual(['Câble HDMI']);
    // A product without any sale is shown with zero.
    expect(texts(fixture, '#least-sold .rank-side strong')).toEqual(['0']);
    expect(text(fixture, '#least-sold')).toContain('vendu(s)');
  });

  it('lists the products out of stock and the ones under their minimum', () => {
    const fixture = create();

    expect(text(fixture, '#out-of-stock')).toContain('Clavier Logitech');
    expect(text(fixture, '#out-of-stock')).toContain('Rupture');
    expect(text(fixture, '#low-stock')).toContain('Écran Samsung');
    expect(text(fixture, '#low-stock')).toContain('2 / 5 min.');
    expect(fixture.nativeElement.querySelector('#orders-by-status canvas')).not.toBeNull();
  });

  it('shows the error of one block without breaking the others, and retries', () => {
    const fixture = create();
    reports.stockAlerts.and.returnValue(throwError(() => new HttpErrorResponse({ status: 0 })));
    fixture.componentInstance.refresh();
    fixture.detectChanges();

    expect(text(fixture, '#stock-alerts .error-panel')).toContain('Serveur injoignable');
    expect(text(fixture, '#best-sellers')).toContain('Laptop Dell');

    reports.stockAlerts.and.returnValue(of(alerts));
    fixture.nativeElement.querySelector('#stock-alerts .error-panel button').click();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('#stock-alerts .error-panel')).toBeNull();
    expect(text(fixture, '#stock-alerts')).toContain('Clavier Logitech');
  });

  it('refuses an invalid period without asking the API', () => {
    const fixture = create();
    reports.sales.calls.reset();

    fixture.componentInstance.form.patchValue({ from: '2026-10-31', to: '2026-10-01' });
    fixture.componentInstance.apply();
    fixture.detectChanges();

    expect(reports.sales).not.toHaveBeenCalled();
    expect(text(fixture, '.period-error')).toContain('doit précéder');
  });

  it('applies the period of the form', () => {
    const fixture = create();

    fixture.componentInstance.form.patchValue({ from: '2026-10-01', to: '2026-10-15' });
    fixture.nativeElement.querySelector('#apply-button').click();

    expect(reports.sales).toHaveBeenCalledWith('DAY', { from: '2026-10-01', to: '2026-10-15' });
    expect(reports.bestSellers).toHaveBeenCalledWith({ from: '2026-10-01', to: '2026-10-15' });
    expect(fixture.componentInstance.periodError).toBeNull();
  });

  it('switches to the 12 last months for the monthly view', () => {
    const fixture = create();

    fixture.componentInstance.form.controls.granularity.setValue('MONTH');
    fixture.componentInstance.onGranularityChange();

    const [granularity, period] = reports.sales.calls.mostRecent().args;
    expect(granularity).toBe('MONTH');
    expect(period).toEqual(defaultPeriod('MONTH'));
    expect(period.from.endsWith('-01')).toBeTrue();
  });
});
