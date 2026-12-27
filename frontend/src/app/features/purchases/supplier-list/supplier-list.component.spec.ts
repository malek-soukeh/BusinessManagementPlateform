import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { RouterTestingModule } from '@angular/router/testing';
import { of } from 'rxjs';

import { Supplier } from '../../../core/models/purchase.models';
import { SupplierService } from '../../../core/services/supplier.service';
import { SharedModule } from '../../../shared/shared.module';
import { SupplierListComponent } from './supplier-list.component';

describe('SupplierListComponent', () => {
  const supplier = (changes: Partial<Supplier> = {}): Supplier => ({
    id: 4, name: 'Sotudis', contactName: 'Mme Ben Ali', email: null, phone: '71 000 000', address: null,
    taxNumber: '1234567A', notes: null, active: true, createdAt: '2026-12-01T00:00:00Z', updatedAt: '2026-12-01T00:00:00Z',
    ...changes
  });
  let suppliers: jasmine.SpyObj<SupplierService>;

  function create(): ComponentFixture<SupplierListComponent> {
    TestBed.configureTestingModule({
      declarations: [SupplierListComponent],
      imports: [SharedModule, NoopAnimationsModule, RouterTestingModule],
      providers: [
        { provide: SupplierService, useValue: suppliers },
        { provide: MatSnackBar, useValue: { open: jasmine.createSpy('open') } }
      ]
    });
    const fixture = TestBed.createComponent(SupplierListComponent);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    suppliers = jasmine.createSpyObj<SupplierService>('SupplierService', ['list', 'deactivate', 'activate']);
    suppliers.list.and.returnValue(of({ content: [supplier()], page: 0, size: 10, totalElements: 1, totalPages: 1 }));
  });

  it('lists the active suppliers and searches by name', fakeAsync(() => {
    const fixture = create();
    expect(suppliers.list).toHaveBeenCalledWith({ q: '', active: true, page: 0, size: 10 });
    expect(fixture.nativeElement.textContent).toContain('Sotudis');
    expect(fixture.nativeElement.textContent).toContain('1234567A');

    fixture.componentInstance.search.setValue(' soto ');
    tick(300);

    expect(suppliers.list).toHaveBeenCalledWith({ q: 'soto', active: true, page: 0, size: 10 });
  }));

  it('deactivates a supplier from its menu, then reloads', () => {
    suppliers.deactivate.and.returnValue(of(supplier({ active: false })));
    const fixture = create();

    (fixture.nativeElement.querySelector('.row-menu-button') as HTMLButtonElement).click();
    fixture.detectChanges();
    (document.querySelector('.deactivate-button') as HTMLButtonElement).click();

    expect(suppliers.deactivate).toHaveBeenCalledWith(4);
    expect(suppliers.list).toHaveBeenCalledTimes(2);
  });
});
