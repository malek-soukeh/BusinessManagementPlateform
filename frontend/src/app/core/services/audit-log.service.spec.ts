import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { environment } from '../../../environments/environment';
import { AuditLogQuery } from '../models/audit-log.models';
import { AuditLogService } from './audit-log.service';

describe('AuditLogService', () => {
  const empty: AuditLogQuery = { q: '', action: '', entityType: '', from: '', to: '', page: 0, size: 20 };
  let service: AuditLogService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    service = TestBed.inject(AuditLogService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('asks the newest entries first and sends no empty filter', () => {
    service.list(empty).subscribe();

    const request = http.expectOne(req => req.url === `${environment.apiUrl}/audit-logs`);
    expect(request.request.method).toBe('GET');
    expect(request.request.params.get('page')).toBe('0');
    expect(request.request.params.get('size')).toBe('20');
    expect(request.request.params.get('sort')).toBe('createdAt,desc');
    for (const name of ['q', 'action', 'entityType', 'from', 'to']) {
      expect(request.request.params.has(name)).toBeFalse();
    }
    request.flush({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
  });

  it('sends the filters that are filled, trimmed', () => {
    service.list({
      q: '  intrus ', action: 'LOGIN_FAILED', entityType: 'USER', from: '2026-10-01', to: '2026-10-31', page: 2, size: 50
    }).subscribe();

    const request = http.expectOne(req => req.url === `${environment.apiUrl}/audit-logs`);
    expect(request.request.params.get('q')).toBe('intrus');
    expect(request.request.params.get('action')).toBe('LOGIN_FAILED');
    expect(request.request.params.get('entityType')).toBe('USER');
    expect(request.request.params.get('from')).toBe('2026-10-01');
    expect(request.request.params.get('to')).toBe('2026-10-31');
    expect(request.request.params.get('page')).toBe('2');
    expect(request.request.params.get('size')).toBe('50');
    request.flush({ content: [], page: 2, size: 50, totalElements: 0, totalPages: 0 });
  });
});
