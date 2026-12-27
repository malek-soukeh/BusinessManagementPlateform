import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { Page } from '../models/page.models';
import {
  PurchaseOrder, PurchaseOrderPayload, PurchaseOrderQuery, PurchaseOrderStatus, PurchaseOrderSummary, ReceptionPayload
} from '../models/purchase.models';

/** Purchase orders to the suppliers and their receptions: ADMIN and MANAGER only. */
@Injectable({ providedIn: 'root' })
export class PurchaseOrderService {
  private readonly url = `${environment.apiUrl}/purchase-orders`;

  constructor(private readonly http: HttpClient) {}

  list(query: PurchaseOrderQuery): Observable<Page<PurchaseOrderSummary>> {
    let params = new HttpParams().set('page', query.page).set('size', query.size).set('sort', 'id,desc');
    if (query.q.trim()) {
      params = params.set('q', query.q.trim());
    }
    if (query.status) {
      params = params.set('status', query.status);
    }
    return this.http.get<Page<PurchaseOrderSummary>>(this.url, { params });
  }

  get(id: number): Observable<PurchaseOrder> {
    return this.http.get<PurchaseOrder>(`${this.url}/${id}`);
  }

  create(payload: PurchaseOrderPayload): Observable<PurchaseOrder> {
    return this.http.post<PurchaseOrder>(this.url, payload);
  }

  update(id: number, payload: PurchaseOrderPayload): Observable<PurchaseOrder> {
    return this.http.put<PurchaseOrder>(`${this.url}/${id}`, payload);
  }

  changeStatus(id: number, status: PurchaseOrderStatus): Observable<PurchaseOrder> {
    return this.http.patch<PurchaseOrder>(`${this.url}/${id}/status`, { status });
  }

  receive(id: number, payload: ReceptionPayload): Observable<PurchaseOrder> {
    return this.http.post<PurchaseOrder>(`${this.url}/${id}/receptions`, payload);
  }

  downloadPdf(id: number): Observable<Blob> {
    return this.http.get(`${this.url}/${id}/pdf`, { responseType: 'blob' });
  }
}
