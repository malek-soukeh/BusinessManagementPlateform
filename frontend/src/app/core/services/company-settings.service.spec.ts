import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { environment } from '../../../environments/environment';
import { CompanySettingsService } from './company-settings.service';

describe('CompanySettingsService', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('reads and saves the single record of the settings', () => {
    const service = TestBed.inject(CompanySettingsService);
    const url = `${environment.apiUrl}/company-settings`;
    const payload = { name: 'Info Plus', address: null, taxNumber: null, phone: null, email: null, bankAccount: null };

    service.get().subscribe();
    service.update(payload).subscribe();

    const read = http.expectOne(req => req.url === url && req.method === 'GET');
    read.flush({});
    const save = http.expectOne(req => req.url === url && req.method === 'PUT');
    expect(save.request.body).toEqual(payload);
    save.flush({});
  });
});
