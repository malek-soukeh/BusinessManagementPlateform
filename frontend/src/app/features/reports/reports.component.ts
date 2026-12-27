import { DOCUMENT } from '@angular/common';
import { Component, LOCALE_ID, OnDestroy, OnInit, inject } from '@angular/core';
import { FormControl, FormGroup } from '@angular/forms';
import { Observable, Subject, Subscription, catchError, concat, map, of, skip, switchMap } from 'rxjs';

import {
  CustomerSales,
  OrdersByStatus,
  ProductSales,
  ReportPeriod,
  SalesGranularity,
  SalesReport,
  StockAlerts,
  VatReport
} from '../../core/models/report.models';
import { ReportService } from '../../core/services/report.service';
import { ThemeService } from '../../core/services/theme.service';
import { extractErrorMessage } from '../../core/utils/http-error.util';
import { prefersReducedMotion } from '../../core/utils/motion.util';
import { ChartPalette, readPalette } from '../dashboard/dashboard-charts';
import { formatIsoDate, defaultPeriod, validatePeriod } from './report-period';
import { BarChart, ordersChart, salesChart } from './reports-charts';

/** State of one block of the page: each block loads, fails and retries on its own. */
interface Section<T> {
  loading: boolean;
  error: string | null;
  data: T | null;
}

const idle = <T>(): Section<T> => ({ loading: true, error: null, data: null });

@Component({
  selector: 'app-reports',
  templateUrl: './reports.component.html',
  styleUrls: ['./reports.component.scss']
})
export class ReportsComponent implements OnInit, OnDestroy {
  private readonly reports = inject(ReportService);
  private readonly theme = inject(ThemeService);
  private readonly document = inject(DOCUMENT);
  private readonly locale = inject(LOCALE_ID);
  private readonly refresh$ = new Subject<void>();
  private readonly subscriptions = new Subscription();
  private readonly initialPeriod = defaultPeriod('DAY');

  readonly reducedMotion = prefersReducedMotion();
  readonly granularities: { value: SalesGranularity; label: string }[] = [
    { value: 'DAY', label: 'Par jour' },
    { value: 'MONTH', label: 'Par mois' }
  ];
  readonly productColumns = ['product', 'quantity', 'amount'];
  readonly customerColumns = ['customer', 'invoices', 'total'];
  readonly vatColumns = ['rate', 'invoiced', 'credited', 'taxable', 'tax'];
  readonly skeletonRows = [0, 1, 2];

  readonly form = new FormGroup({
    granularity: new FormControl<SalesGranularity>('DAY', { nonNullable: true }),
    from: new FormControl(this.initialPeriod.from, { nonNullable: true }),
    to: new FormControl(this.initialPeriod.to, { nonNullable: true })
  });

  /** The period currently shown: the form is only applied by the "Appliquer" button. */
  current: { granularity: SalesGranularity; period: ReportPeriod } = {
    granularity: 'DAY',
    period: this.initialPeriod
  };
  periodError: string | null = null;

  sales: Section<SalesReport> = idle();
  bestSellers: Section<ProductSales[]> = idle();
  leastSold: Section<ProductSales[]> = idle();
  productSales: Section<ProductSales[]> = idle();
  customerSales: Section<CustomerSales[]> = idle();
  vat: Section<VatReport> = idle();
  stock: Section<StockAlerts> = idle();
  orders: Section<OrdersByStatus> = idle();

  salesChart: BarChart | null = null;
  ordersChart: BarChart | null = null;

  get refreshing(): boolean {
    return [this.sales, this.bestSellers, this.leastSold, this.productSales, this.customerSales, this.vat, this.stock, this.orders]
      .some(section => section.loading);
  }

  get granularityLabel(): string {
    return this.current.granularity === 'DAY' ? 'par jour' : 'par mois';
  }

  get periodText(): string {
    return `Du ${formatIsoDate(this.current.period.from)} au ${formatIsoDate(this.current.period.to)}`;
  }

  get averageInvoice(): number | null {
    const report = this.sales.data;
    return report && report.invoiceCount > 0 ? report.totalSales / report.invoiceCount : null;
  }

  ngOnInit(): void {
    this.bind(() => this.reports.sales(this.current.granularity, this.current.period),
      'Impossible de charger les ventes.', () => this.sales, section => this.onSales(section));
    this.bind(() => this.reports.bestSellers(this.current.period),
      'Impossible de charger les produits les plus vendus.', () => this.bestSellers, section => (this.bestSellers = section));
    this.bind(() => this.reports.leastSold(this.current.period),
      'Impossible de charger les produits les moins vendus.', () => this.leastSold, section => (this.leastSold = section));
    this.bind(() => this.reports.salesByProduct(this.current.period),
      'Impossible de charger les ventes par produit.', () => this.productSales, section => (this.productSales = section));
    this.bind(() => this.reports.salesByCustomer(this.current.period),
      'Impossible de charger les ventes par client.', () => this.customerSales, section => (this.customerSales = section));
    this.bind(() => this.reports.vat(this.current.period),
      'Impossible de charger la TVA collectée.', () => this.vat, section => (this.vat = section));
    this.bind(() => this.reports.stockAlerts(),
      'Impossible de charger les alertes de stock.', () => this.stock, section => (this.stock = section));
    this.bind(() => this.reports.ordersByStatus(),
      'Impossible de charger les commandes par statut.', () => this.orders, section => this.onOrders(section));

    // The chart colors come from the theme: they are drawn again when it changes.
    this.subscriptions.add(this.theme.mode$.pipe(skip(1)).subscribe(() => this.rebuildCharts()));

    this.refresh();
  }

  ngOnDestroy(): void {
    this.subscriptions.unsubscribe();
  }

  /** Loads everything again for the period that is shown. */
  refresh(): void {
    this.refresh$.next();
  }

  /** Applies the period of the form, unless it is invalid. */
  apply(): void {
    const { granularity, from, to } = this.form.getRawValue();
    this.periodError = validatePeriod(granularity, from, to);
    if (this.periodError) {
      return;
    }
    this.current = { granularity, period: { from, to } };
    this.refresh();
  }

  /** Each view has its own natural period: the 30 last days, or the 12 last months. */
  onGranularityChange(): void {
    this.form.patchValue(defaultPeriod(this.form.controls.granularity.value));
    this.apply();
  }

  trackByProduct(_index: number, product: { productId: number }): number {
    return product.productId;
  }

  trackByCustomer(_index: number, customer: CustomerSales): number {
    return customer.customerId;
  }

  /** Reloads a block on each refresh; the previous data stays visible while the new one loads. */
  private bind<T>(
    request: () => Observable<T>, fallback: string, read: () => Section<T>, write: (section: Section<T>) => void
  ): void {
    this.subscriptions.add(
      this.refresh$
        .pipe(
          switchMap(() => concat(
            of<Section<T>>({ ...read(), loading: true, error: null }),
            request().pipe(
              map((data): Section<T> => ({ loading: false, error: null, data })),
              catchError((error: unknown) =>
                of<Section<T>>({ loading: false, error: extractErrorMessage(error, fallback), data: null }))
            )
          ))
        )
        .subscribe(write)
    );
  }

  private onSales(section: Section<SalesReport>): void {
    this.sales = section;
    if (!section.loading) {
      this.salesChart = section.data ? this.buildSalesChart(section.data) : null;
    }
  }

  private onOrders(section: Section<OrdersByStatus>): void {
    this.orders = section;
    if (!section.loading) {
      this.ordersChart = section.data ? this.buildOrdersChart(section.data) : null;
    }
  }

  private rebuildCharts(): void {
    if (this.sales.data) {
      this.salesChart = this.buildSalesChart(this.sales.data);
    }
    if (this.orders.data) {
      this.ordersChart = this.buildOrdersChart(this.orders.data);
    }
  }

  private buildSalesChart(report: SalesReport): BarChart {
    return salesChart(report, this.palette(), this.textColor(), this.locale, !this.reducedMotion);
  }

  private buildOrdersChart(orders: OrdersByStatus): BarChart {
    return ordersChart(orders, this.palette(), this.textColor(), this.locale, !this.reducedMotion);
  }

  private palette(): ChartPalette {
    return readPalette(this.document.body);
  }

  private textColor(): string {
    return getComputedStyle(this.document.body).color || '#475569';
  }
}
