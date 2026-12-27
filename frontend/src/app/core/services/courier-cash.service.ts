import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { CashHandover, CourierCash, HandoverPayload } from '../models/courier-cash.models';
import { Page } from '../models/page.models';

/** The money the couriers collect at the deliveries, until they hand it over to a manager. */
@Injectable({ providedIn: 'root' })
export class CourierCashService {
  private readonly url = `${environment.apiUrl}/couriers`;

  constructor(private readonly http: HttpClient) {}

  /** The couriers who hold something (ADMIN, MANAGER). */
  pending(): Observable<CourierCash[]> {
    return this.http.get<CourierCash[]>(`${this.url}/cash`);
  }

  /** What the connected courier holds. */
  mine(): Observable<CourierCash> {
    return this.http.get<CourierCash>(`${this.url}/me/cash`);
  }

  handOver(courierId: number, payload: HandoverPayload): Observable<CashHandover> {
    return this.http.post<CashHandover>(`${this.url}/${courierId}/handovers`, payload);
  }

  /** The latest first. */
  history(page: number, size: number): Observable<Page<CashHandover>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<Page<CashHandover>>(`${this.url}/handovers`, { params });
  }
}
