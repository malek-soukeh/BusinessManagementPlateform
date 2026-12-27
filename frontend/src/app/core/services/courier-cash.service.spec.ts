import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { environment } from '../../../environments/environment';
import { CourierCashService } from './courier-cash.service';

describe('CourierCashService', () => {
  const url = `${environment.apiUrl}/couriers`;
  let service: CourierCashService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    service = TestBed.inject(CourierCashService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('reads what the couriers hold and receives a handover', () => {
    service.pending().subscribe();
    http.expectOne(`${url}/cash`);
    service.mine().subscribe();
    http.expectOne(`${url}/me/cash`);
    service.history(0, 20).subscribe();
    http.expectOne(`${url}/handovers?page=0&size=20`);
    service.handOver(6, { expectedCash: 80, receivedCash: 79, note: 'Manque' }).subscribe();

    expect(http.expectOne(`${url}/6/handovers`).request.body).toEqual({ expectedCash: 80, receivedCash: 79, note: 'Manque' });
  });
});
