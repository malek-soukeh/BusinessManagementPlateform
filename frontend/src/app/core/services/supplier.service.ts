import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { Page } from '../models/page.models';
import { Supplier, SupplierPayload, SupplierQuery } from '../models/purchase.models';

/** Suppliers: ADMIN and MANAGER only. */
@Injectable({ providedIn: 'root' })
export class SupplierService {
  private readonly url = `${environment.apiUrl}/suppliers`;

  constructor(private readonly http: HttpClient) {}

  list(query: SupplierQuery): Observable<Page<Supplier>> {
    let params = new HttpParams().set('page', query.page).set('size', query.size).set('sort', 'name,asc');
    if (query.q.trim()) {
      params = params.set('q', query.q.trim());
    }
    if (query.active !== null) {
      params = params.set('active', query.active);
    }
    return this.http.get<Page<Supplier>>(this.url, { params });
  }

  get(id: number): Observable<Supplier> {
    return this.http.get<Supplier>(`${this.url}/${id}`);
  }

  create(payload: SupplierPayload): Observable<Supplier> {
    return this.http.post<Supplier>(this.url, payload);
  }

  update(id: number, payload: SupplierPayload): Observable<Supplier> {
    return this.http.put<Supplier>(`${this.url}/${id}`, payload);
  }

  deactivate(id: number): Observable<Supplier> {
    return this.http.delete<Supplier>(`${this.url}/${id}`);
  }

  activate(id: number): Observable<Supplier> {
    return this.http.post<Supplier>(`${this.url}/${id}/activate`, {});
  }
}
