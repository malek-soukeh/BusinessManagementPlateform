import { registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID, SimpleChange } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';

import { CustomerRisk, needsAttention } from '../../../core/models/customer.models';
import { CustomerService } from '../../../core/services/customer.service';
import { SharedModule } from '../../shared.module';
import { CustomerRiskComponent } from './customer-risk.component';

registerLocaleData(localeFr);

describe('CustomerRiskComponent', () => {
  const risk = (changes: Partial<CustomerRisk> = {}): CustomerRisk => ({
    customerId: 3, level: 'GOOD', score: 92, openInvoices: 1, outstanding: 500, overdueInvoices: 0, overdueAmount: 0,
    maxDaysLate: 0, paidInvoices: 4, onTimeRate: 100, averageDaysLate: 0, creditLimit: null, availableCredit: null,
    creditExceeded: false, ...changes
  });

  let service: jasmine.SpyObj<CustomerService>;

  function create(customerId: number | null, detailed = false): ComponentFixture<CustomerRiskComponent> {
    TestBed.configureTestingModule({
      imports: [SharedModule],
      providers: [{ provide: CustomerService, useValue: service }, { provide: LOCALE_ID, useValue: 'fr' }]
    });
    const fixture = TestBed.createComponent(CustomerRiskComponent);
    fixture.componentInstance.customerId = customerId;
    fixture.componentInstance.detailed = detailed;
    fixture.componentInstance.ngOnChanges({ customerId: new SimpleChange(null, customerId, true) });
    fixture.detectChanges();
    return fixture;
  }

  const text = (fixture: ComponentFixture<CustomerRiskComponent>) =>
    (fixture.nativeElement.textContent as string).replace(/\s+/g, ' ').trim();

  beforeEach(() => {
    service = jasmine.createSpyObj<CustomerService>('CustomerService', ['risk']);
    service.risk.and.returnValue(of(risk()));
  });

  it('stays silent in a form for a reliable customer', () => {
    expect(text(create(3))).toBe('');
    expect(service.risk).toHaveBeenCalledWith(3);
  });

  it('warns in a form about a customer at risk, with the reasons', () => {
    service.risk.and.returnValue(of(risk({
      level: 'RISKY', score: 30, overdueInvoices: 2, overdueAmount: 1500.5, maxDaysLate: 45,
      onTimeRate: 50, averageDaysLate: 12, creditLimit: 1000, availableCredit: -500, creditExceeded: true
    })));

    const content = text(create(3));

    expect(content).toContain('Attention : client à risque');
    expect(content).toContain('Score 30/100');
    expect(content).toMatch(/2 factures en retard, jusqu'à 45 jours \(1\D500,500 TND\)/);
    expect(content).toContain('50 % des 4 factures payées à temps, retard moyen de 12 jours');
    expect(content).toMatch(/Plafond de crédit dépassé de 500,000 TND \(plafond : 1\D000,000 TND\)/);
  });

  it('shows the risk of an employee without amounts', () => {
    service.risk.and.returnValue(of(risk({
      level: 'WATCH', score: 60, overdueInvoices: 1, overdueAmount: null, maxDaysLate: 20, outstanding: null
    })));

    const content = text(create(3));

    expect(content).toContain('client à surveiller');
    expect(content).toContain('1 facture en retard, jusqu\'à 20 jours.');
    expect(content).not.toContain('TND');
  });

  it('always shows the detailed risk in the customer form', () => {
    const fixture = create(3, true);

    expect(text(fixture)).toContain('Risque de paiement : fiable');
    expect(fixture.nativeElement.querySelector('.score-bar')).not.toBeNull();
  });

  it('presents a new customer as such', () => {
    service.risk.and.returnValue(of(risk({ level: 'NEW', score: null, openInvoices: 0, paidInvoices: 0, onTimeRate: null })));

    expect(text(create(3, true))).toContain('pas encore d\'historique de paiement');
  });

  it('shows nothing without customer or when the risk cannot be read', () => {
    expect(text(create(null))).toBe('');
    expect(service.risk).not.toHaveBeenCalled();

    TestBed.resetTestingModule();
    service.risk.and.returnValue(throwError(() => new Error('down')));
    expect(text(create(3, true))).toBe('');
  });

  it('warns about a watched customer or an exceeded limit only', () => {
    expect(needsAttention(risk())).toBeFalse();
    expect(needsAttention(risk({ level: 'WATCH' }))).toBeTrue();
    expect(needsAttention(risk({ creditExceeded: true }))).toBeTrue();
    expect(needsAttention(risk({ level: 'NEW' }))).toBeFalse();
  });
});
