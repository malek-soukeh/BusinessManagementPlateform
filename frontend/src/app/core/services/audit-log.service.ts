import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { AuditLog, AuditLogQuery } from '../models/audit-log.models';
import { Page } from '../models/page.models';

/** Read-only access to the audit trail (administrators and managers). */
@Injectable({ providedIn: 'root' })
export class AuditLogService {
  private readonly url = `${environment.apiUrl}/audit-logs`;

  constructor(private readonly http: HttpClient) {}

  list(query: AuditLogQuery): Observable<Page<AuditLog>> {
    let params = new HttpParams()
      .set('page', query.page)
      .set('size', query.size)
      .set('sort', 'createdAt,desc');

    const filters: [string, string][] = [
      ['q', query.q],
      ['action', query.action],
      ['entityType', query.entityType],
      ['from', query.from],
      ['to', query.to]
    ];
    for (const [name, value] of filters) {
      if (value.trim()) {
        params = params.set(name, value.trim());
      }
    }
    return this.http.get<Page<AuditLog>>(this.url, { params });
  }
}
