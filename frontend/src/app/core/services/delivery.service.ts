import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { Courier, Delivery, DeliveryFailureReason, DeliveryPayload } from '../models/delivery.models';
import { Page } from '../models/page.models';

/**
 * Deliveries. ADMIN and MANAGER give an order to a courier; a COURIER sees and moves only his own
 * deliveries (the API filters them).
 */
@Injectable({ providedIn: 'root' })
export class DeliveryService {
  private readonly url = `${environment.apiUrl}/deliveries`;

  constructor(private readonly http: HttpClient) {}

  /** Still to make (earliest planned first), or done (latest first). */
  list(delivered: boolean, page: number, size: number): Observable<Page<Delivery>> {
    const params = new HttpParams().set('delivered', delivered).set('page', page).set('size', size);
    return this.http.get<Page<Delivery>>(this.url, { params });
  }

  /** The courier leaves: the order becomes shipped. */
  start(id: number): Observable<Delivery> {
    return this.http.post<Delivery>(`${this.url}/${id}/start`, {});
  }

  /** The goods were received: the order becomes delivered. */
  complete(id: number, recipientName: string): Observable<Delivery> {
    return this.http.post<Delivery>(`${this.url}/${id}/complete`, { recipientName });
  }

  /** The goods come back: the order is confirmed again, to be planned again or cancelled. */
  fail(id: number, reason: DeliveryFailureReason, note: string | null): Observable<Delivery> {
    return this.http.post<Delivery>(`${this.url}/${id}/fail`, { reason, note });
  }

  /** Same, reported by a manager for a shipped order, with or without a courier. */
  failByManager(orderId: number, reason: DeliveryFailureReason, note: string | null): Observable<void> {
    return this.http.post<void>(`${environment.apiUrl}/orders/${orderId}/delivery-failure`, { reason, note });
  }

  couriers(): Observable<Courier[]> {
    return this.http.get<Courier[]>(`${this.url}/couriers`);
  }

  /** The delivery of an order, null (204) when it has none. */
  findByOrder(orderId: number): Observable<Delivery | null> {
    return this.http.get<Delivery | null>(`${environment.apiUrl}/orders/${orderId}/delivery`);
  }

  assign(orderId: number, payload: DeliveryPayload): Observable<Delivery> {
    return this.http.put<Delivery>(`${environment.apiUrl}/orders/${orderId}/delivery`, payload);
  }
}
