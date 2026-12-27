import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { Courier, Delivery, DeliveryFailureReason, DeliveryPayload, RefusalPayload } from '../models/delivery.models';
import { CreditNote, CreditNotePayload, Invoice } from '../models/invoice.models';
import { Page } from '../models/page.models';
import { PaymentMethod } from '../models/payment.models';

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

  /**
   * The goods were received: the order becomes delivered.
   * @param paymentMethod how the customer paid the courier, in full; null when nothing was to collect (cash)
   */
  complete(id: number, recipientName: string, paymentMethod: PaymentMethod | null): Observable<Delivery> {
    return this.http.post<Delivery>(`${this.url}/${id}/complete`, { recipientName, paymentMethod });
  }

  /** The customer refuses part of the goods at the door: the order keeps the rest. */
  refuse(id: number, payload: RefusalPayload): Observable<Delivery> {
    return this.http.post<Delivery>(`${this.url}/${id}/refusal`, payload);
  }

  /** The invoice of a delivery the courier made, for a return. */
  invoice(id: number): Observable<Invoice> {
    return this.http.get<Invoice>(`${this.url}/${id}/invoice`);
  }

  /** The customer gives goods back to the courier. */
  createCreditNote(id: number, payload: CreditNotePayload): Observable<CreditNote> {
    return this.http.post<CreditNote>(`${this.url}/${id}/credit-notes`, payload);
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
