import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { Page } from '../models/page.models';
import { Quote, QuotePayload, QuoteQuery, QuoteStatus, QuoteSummary } from '../models/quote.models';

/**
 * Quotes. Every role makes and handles them; an EMPLOYEE only his own (the API filters them).
 */
@Injectable({ providedIn: 'root' })
export class QuoteService {
  private readonly url = `${environment.apiUrl}/quotes`;

  constructor(private readonly http: HttpClient) {}

  list(query: QuoteQuery): Observable<Page<QuoteSummary>> {
    let params = new HttpParams()
      .set('page', query.page)
      .set('size', query.size)
      .set('sort', 'id,desc');
    if (query.q.trim()) {
      params = params.set('q', query.q.trim());
    }
    if (query.status) {
      params = params.set('status', query.status);
    }
    if (query.customerId !== null) {
      params = params.set('customerId', query.customerId);
    }
    return this.http.get<Page<QuoteSummary>>(this.url, { params });
  }

  get(id: number): Observable<Quote> {
    return this.http.get<Quote>(`${this.url}/${id}`);
  }

  /** The quote is created as a draft, at the current selling prices. */
  create(payload: QuotePayload): Observable<Quote> {
    return this.http.post<Quote>(this.url, payload);
  }

  /** Only a draft can be modified; the lines are priced again at the current selling prices. */
  update(id: number, payload: QuotePayload): Observable<Quote> {
    return this.http.put<Quote>(`${this.url}/${id}`, payload);
  }

  /** SENT, ACCEPTED or REJECTED, following QUOTE_TRANSITIONS. */
  changeStatus(id: number, status: QuoteStatus): Observable<Quote> {
    return this.http.patch<Quote>(`${this.url}/${id}/status`, { status });
  }

  /** New validity date; an expired quote is open again, at the same prices. */
  extend(id: number, validUntil: string): Observable<Quote> {
    return this.http.post<Quote>(`${this.url}/${id}/extend`, { validUntil });
  }

  /** Creates a pending order with the same lines and prices; the quote then points to it. */
  convert(id: number): Observable<Quote> {
    return this.http.post<Quote>(`${this.url}/${id}/convert`, {});
  }

  downloadPdf(id: number): Observable<Blob> {
    return this.http.get(`${this.url}/${id}/pdf`, { responseType: 'blob' });
  }
}
