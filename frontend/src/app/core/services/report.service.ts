import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { CashForecast } from '../models/cash-forecast.models';
import { RestockReport } from '../models/restock.models';
import {
  CustomerSales,
  OrdersByStatus,
  ProductSales,
  ReportPeriod,
  SalesGranularity,
  SalesReport,
  StockAlerts
} from '../models/report.models';

/** Reports of the management (administrators and managers only: the API answers 403 to the others). */
@Injectable({ providedIn: 'root' })
export class ReportService {
  private readonly url = `${environment.apiUrl}/reports`;

  constructor(private readonly http: HttpClient) {}

  sales(granularity: SalesGranularity, period: ReportPeriod): Observable<SalesReport> {
    const params = this.periodParams(period).set('granularity', granularity);
    return this.http.get<SalesReport>(`${this.url}/sales`, { params });
  }

  salesByProduct(period: ReportPeriod): Observable<ProductSales[]> {
    return this.http.get<ProductSales[]>(`${this.url}/sales/products`, { params: this.periodParams(period) });
  }

  salesByCustomer(period: ReportPeriod): Observable<CustomerSales[]> {
    return this.http.get<CustomerSales[]>(`${this.url}/sales/customers`, { params: this.periodParams(period) });
  }

  bestSellers(period: ReportPeriod, limit = 5): Observable<ProductSales[]> {
    const params = this.periodParams(period).set('limit', limit);
    return this.http.get<ProductSales[]>(`${this.url}/products/best-sellers`, { params });
  }

  /** The active products that sell the least, the ones without any sale included. */
  leastSold(period: ReportPeriod, limit = 5): Observable<ProductSales[]> {
    const params = this.periodParams(period).set('limit', limit);
    return this.http.get<ProductSales[]>(`${this.url}/products/least-sold`, { params });
  }

  stockAlerts(): Observable<StockAlerts> {
    return this.http.get<StockAlerts>(`${this.url}/products/stock-alerts`);
  }

  /** Number of orders per status, over all dates. */
  /** When the unpaid invoices should be collected, week by week (ADMIN and MANAGER). */
  cashForecast(weeks: number): Observable<CashForecast> {
    return this.http.get<CashForecast>(`${this.url}/cash-forecast`, { params: { weeks } });
  }

  /** The products to order from the suppliers, from the sales of the last `days` days (ADMIN and MANAGER). */
  restock(days: number): Observable<RestockReport> {
    return this.http.get<RestockReport>(`${this.url}/restock`, { params: { days } });
  }

  ordersByStatus(): Observable<OrdersByStatus> {
    return this.http.get<OrdersByStatus>(`${this.url}/orders/by-status`);
  }

  private periodParams(period: ReportPeriod): HttpParams {
    return new HttpParams().set('from', period.from).set('to', period.to);
  }
}
