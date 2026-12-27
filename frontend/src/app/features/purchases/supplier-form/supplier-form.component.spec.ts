import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { RouterTestingModule } from '@angular/router/testing';
import { of, throwError } from 'rxjs';

import { Supplier } from '../../../core/models/purchase.models';
import { SupplierService } from '../../../core/services/supplier.service';
import { SharedModule } from '../../../shared/shared.module';
import { SupplierFormComponent } from './supplier-form.component';

describe('SupplierFormComponent', () => {
  const supplier: Supplier = {
    id: 4, name: 'Sotudis', contactName: 'Mme Ben Ali', email: null, phone: '71 000 000', address: 'Tunis',
    taxNumber: '1234567A', notes: null, active: true, createdAt: '2026-12-01T00:00:00Z', updatedAt: '2026-12-01T00:00:00Z'
  };
  let suppliers: jasmine.SpyObj<SupplierService>;
  let router: Router;

  function create(id?: string): ComponentFixture<SupplierFormComponent> {
    TestBed.configureTestingModule({
      declarations: [SupplierFormComponent],
      imports: [SharedModule, NoopAnimationsModule, RouterTestingModule],
      providers: [
        { provide: SupplierService, useValue: suppliers },
        { provide: MatSnackBar, useValue: { open: jasmine.createSpy('open') } },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap(id ? { id } : {}) } } }
      ]
    });
    router = TestBed.inject(Router);
    spyOn(router, 'navigate').and.resolveTo(true);
    const fixture = TestBed.createComponent(SupplierFormComponent);
    fixture.detectChanges();
    return fixture;
  }

  function type(fixture: ComponentFixture<SupplierFormComponent>, name: string, value: string): void {
    const input = fixture.nativeElement.querySelector(`[formControlName="${name}"]`) as HTMLInputElement;
    input.value = value;
    input.dispatchEvent(new Event('input'));
  }

  function save(fixture: ComponentFixture<SupplierFormComponent>): void {
    (fixture.nativeElement.querySelector('button[type="submit"]') as HTMLButtonElement).click();
    fixture.detectChanges();
  }

  beforeEach(() => {
    suppliers = jasmine.createSpyObj<SupplierService>('SupplierService', ['get', 'create', 'update']);
  });

  it('creates a supplier with only what was typed', () => {
    suppliers.create.and.returnValue(of(supplier));
    const fixture = create();

    save(fixture);
    expect(suppliers.create).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Le nom est obligatoire.');

    type(fixture, 'name', '  Sotudis ');
    type(fixture, 'phone', '71 000 000');
    save(fixture);

    expect(suppliers.create).toHaveBeenCalledWith({
      name: 'Sotudis', contactName: null, email: null, phone: '71 000 000', address: null, taxNumber: null, notes: null
    });
    expect(router.navigate).toHaveBeenCalledWith(['/suppliers']);
  });

  it('edits a supplier and says when its tax number is taken', () => {
    suppliers.get.and.returnValue(of(supplier));
    suppliers.update.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 409, error: { code: 'TAX_NUMBER_ALREADY_USED', message: 'Tax number already in use: 1234567A' }
    })));
    const fixture = create('4');
    expect((fixture.nativeElement.querySelector('[formControlName="name"]') as HTMLInputElement).value).toBe('Sotudis');

    save(fixture);

    expect(suppliers.update).toHaveBeenCalledWith(4, jasmine.objectContaining({ taxNumber: '1234567A', address: 'Tunis' }));
    expect(fixture.nativeElement.textContent).toContain('Ce matricule fiscal est déjà utilisé.');
    expect(router.navigate).not.toHaveBeenCalled();
  });
});
