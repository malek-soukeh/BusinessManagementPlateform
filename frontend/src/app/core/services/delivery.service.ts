import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { Courier, Delivery, DeliveryPayload } from '../models/delivery.models';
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
