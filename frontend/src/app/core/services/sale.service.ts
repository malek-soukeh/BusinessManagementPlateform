import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { Page } from '../models/page.models';
import { Sale, SaleCategory, SaleCustomer, SalePayload, SaleSettings } from '../models/sale.models';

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

  /** ADMIN and MANAGER only: the stock is given back, the invoice cancelled, the payment marked as refunded. */
  cancel(id: number, reason: string): Observable<Sale> {
    return this.http.post<Sale>(`${this.url}/${id}/cancel`, { reason });
  }

  /** The latest first. */
  list(page: number, size: number): Observable<Page<Sale>> {
    return this.http.get<Page<Sale>>(this.url, { params: new HttpParams().set('page', page).set('size', size) });
  }
}
