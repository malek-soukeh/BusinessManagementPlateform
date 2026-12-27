import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { Page } from '../models/page.models';
import {
  CancelSalePayload, DaySales, Sale, SaleApprover, SaleCategory, SaleCustomer, SalePayload, SaleSettings
} from '../models/sale.models';

/** Sales at the counter: ADMIN, MANAGER and CASHIER, who only sees his own sales (the API filters them). */
@Injectable({ providedIn: 'root' })
export class SaleService {
  private readonly url = `${environment.apiUrl}/sales`;

  constructor(private readonly http: HttpClient) {}

  settings(): Observable<SaleSettings> {
    return this.http.get<SaleSettings>(`${this.url}/settings`);
  }

  /** The categories that have products on sale, by name. */
  categories(): Observable<SaleCategory[]> {
    return this.http.get<SaleCategory[]>(`${this.url}/categories`);
  }

  /** The active customers matching at least 2 characters. */
  customers(q: string): Observable<SaleCustomer[]> {
    return this.http.get<SaleCustomer[]>(`${this.url}/customers`, { params: new HttpParams().set('q', q) });
  }

  sell(payload: SalePayload): Observable<Sale> {
    return this.http.post<Sale>(this.url, payload);
  }

  /**
   * The stock is given back, the invoice cancelled, the payment marked as refunded. A cashier cancels only his own
   * sales of the day, with a manager and his PIN (D54).
   */
  cancel(id: number, payload: CancelSalePayload): Observable<Sale> {
    return this.http.post<Sale>(`${this.url}/${id}/cancel`, payload);
  }

  /** The managers who chose a PIN. */
  approvers(): Observable<SaleApprover[]> {
    return this.http.get<SaleApprover[]>(`${this.url}/approvers`);
  }

  /** The sales of a day (yyyy-MM-dd), today when none is given; always today for a cashier. */
  day(date?: string): Observable<DaySales> {
    const params = date ? new HttpParams().set('date', date) : undefined;
    return this.http.get<DaySales>(`${this.url}/day`, { params });
  }

  /** The latest first. */
  list(page: number, size: number): Observable<Page<Sale>> {
    return this.http.get<Page<Sale>>(this.url, { params: new HttpParams().set('page', page).set('size', size) });
  }
}
