import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { CompanySettings, CompanySettingsPayload } from '../models/company-settings.models';

/** The company settings: administrators only. */
@Injectable({ providedIn: 'root' })
export class CompanySettingsService {
  private readonly url = `${environment.apiUrl}/company-settings`;

  constructor(private readonly http: HttpClient) {}

  get(): Observable<CompanySettings> {
    return this.http.get<CompanySettings>(this.url);
  }

  update(payload: CompanySettingsPayload): Observable<CompanySettings> {
    return this.http.put<CompanySettings>(this.url, payload);
  }
}
