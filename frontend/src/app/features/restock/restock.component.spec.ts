import { registerLocaleData } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { RouterTestingModule } from '@angular/router/testing';
import { of, throwError } from 'rxjs';

import { RestockItem, RestockReport, restockCsv } from '../../core/models/restock.models';
import { ReportService } from '../../core/services/report.service';
import { SharedModule } from '../../shared/shared.module';
import { RestockComponent } from './restock.component';

registerLocaleData(localeFr);

describe('RestockComponent', () => {
  const item = (changes: Partial<RestockItem> = {}): RestockItem => ({
    productId: 2, reference: 'LAP-001', name: 'Laptop', categoryName: 'Informatique', quantity: 10,
    pendingQuantity: 0, available: 10, incomingQuantity: 0, minimumStock: 0, soldUnits: 180, averageDailySales: 2, daysLeft: 5,
    stockoutDate: '2026-12-22', urgency: 'CRITICAL', suggestedQuantity: 64, purchasePrice: 1500, estimatedCost: 96000,
    ...changes
  });
  const report = (changes: Partial<RestockReport> = {}): RestockReport => ({
    periodDays: 90, leadDays: 7, coverageDays: 30, criticalCount: 2, soonCount: 1, totalEstimatedCost: 107750,
    items: [
      item(),
      item({ productId: 4, reference: 'MOU-1', name: 'Souris', quantity: 30, pendingQuantity: 35, available: -5,
        soldUnits: 0, averageDailySales: 0, daysLeft: null, stockoutDate: null, suggestedQuantity: 5,
        purchasePrice: 10, estimatedCost: 50 }),
      item({ productId: 1, reference: 'SCR-1', name: 'Écran', quantity: 40, available: 40, incomingQuantity: 30, minimumStock: 5,
        daysLeft: 20, stockoutDate: '2027-01-06', urgency: 'SOON', suggestedQuantity: 39, purchasePrice: 300,
        estimatedCost: 11700 })
    ],
    ...changes
  });

  let reports: jasmine.SpyObj<ReportService>;

  function create(): ComponentFixture<RestockComponent> {
    TestBed.configureTestingModule({
      declarations: [RestockComponent],
      imports: [SharedModule, NoopAnimationsModule, RouterTestingModule],
      providers: [{ provide: ReportService, useValue: reports }, { provide: LOCALE_ID, useValue: 'fr' }]
    });
    const fixture = TestBed.createComponent(RestockComponent);
    fixture.detectChanges();
    return fixture;
  }

  const cells = (fixture: ComponentFixture<RestockComponent>, column: string) =>
    Array.from<Element>(fixture.nativeElement.querySelectorAll(`td.mat-column-${column}`))
      .map(cell => (cell.textContent ?? '').replace(/\s+/g, ' ').trim());

  beforeEach(() => {
    reports = jasmine.createSpyObj<ReportService>('ReportService', ['restock']);
    reports.restock.and.returnValue(of(report()));
  });

  it('lists the products to order, the most urgent first, with the key figures', () => {
    const fixture = create();
    const text = (fixture.nativeElement.textContent as string).replace(/\s+/g, ' ');

    expect(reports.restock).toHaveBeenCalledWith(90);
    expect(cells(fixture, 'urgency')).toEqual(['Urgent', 'Urgent', 'Bientôt']);
    expect(cells(fixture, 'order')).toEqual(['64', '5', '39']);
    expect(cells(fixture, 'stockout')[0]).toContain('épuisé dans 5 j');
    expect(cells(fixture, 'stockout')[1]).toBe('en rupture');
    expect(cells(fixture, 'stock')[1]).toContain('dont 35 réservé(s)');
    expect(cells(fixture, 'stock')[2]).toContain('+ 30 attendu(s)');
    expect(cells(fixture, 'stock')[0]).not.toContain('attendu');
    expect(text).toMatch(/107\D750,000 TND/);
    expect((fixture.nativeElement.querySelector('td.mat-column-product a') as HTMLAnchorElement).getAttribute('href'))
      .toBe('/inventory/2');
  });

  it('says a product that does not sell has no stockout date', () => {
    const fixture = create();

    expect(fixture.componentInstance.stockoutLabel(item({ daysLeft: null, available: 3 }))).toBeNull();
    expect(fixture.componentInstance.stockoutLabel(item({ daysLeft: 0, available: 1 }))).toBe('épuisé aujourd\'hui');
  });

  it('changes the period of sales observed', () => {
    const fixture = create();

    fixture.componentInstance.setDays(30);
    fixture.componentInstance.setDays(30);

    expect(reports.restock.calls.allArgs()).toEqual([[90], [30]]);
  });

  it('exports the list as a CSV file for the supplier', () => {
    spyOn(URL, 'createObjectURL').and.returnValue('blob:csv');
    let clicked: HTMLAnchorElement | null = null;
    spyOn(HTMLAnchorElement.prototype, 'click').and.callFake(function (this: HTMLAnchorElement) {
      clicked = this;
    });
    const fixture = create();

    (fixture.nativeElement.querySelector('#export-button') as HTMLButtonElement).click();

    expect(clicked!.download).toMatch(/^reapprovisionnement-\d{4}-\d{2}-\d{2}\.csv$/);
  });

  it('opens a purchase order with the suggested quantities', () => {
    const fixture = create();

    const link = fixture.nativeElement.querySelector('#order-button') as HTMLAnchorElement;

    expect(link.getAttribute('href')).toBe('/purchases/new?products=2:64,4:5,1:39');
  });

  it('writes the CSV the way Excel reads it in French', () => {
    const csv = restockCsv([item(), item({ name: 'Écran 24"; Full HD', urgency: 'SOON', estimatedCost: 300.5 })]).split('\r\n');

    expect(csv[0]).toBe('Référence;Désignation;Quantité à commander;Prix d\'achat HT;Coût estimé HT;Urgence');
    expect(csv[1]).toBe('LAP-001;Laptop;64;1500,000;96000,000;Urgent');
    expect(csv[2]).toBe('LAP-001;"Écran 24""; Full HD";64;1500,000;300,500;Bientôt');
  });

  it('says when nothing has to be ordered, and disables the export', () => {
    reports.restock.and.returnValue(of(report({ criticalCount: 0, soonCount: 0, totalEstimatedCost: 0, items: [] })));

    const fixture = create();

    expect(fixture.nativeElement.textContent).toContain('Aucun produit à commander.');
    expect((fixture.nativeElement.querySelector('#export-button') as HTMLButtonElement).disabled).toBeTrue();
  });

  it('shows the error and lets the user try again', () => {
    reports.restock.and.returnValue(throwError(() => new HttpErrorResponse({ status: 500 })));
    const fixture = create();

    expect(fixture.componentInstance.error).toBeTruthy();

    reports.restock.and.returnValue(of(report()));
    fixture.componentInstance.reload();

    expect(fixture.componentInstance.report).not.toBeNull();
  });
});
