import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { RouterTestingModule } from '@angular/router/testing';
import { of } from 'rxjs';

import { ProductService } from '../../../core/services/product.service';
import { PurchaseOrderService } from '../../../core/services/purchase-order.service';
import { SupplierService } from '../../../core/services/supplier.service';
import { SharedModule } from '../../../shared/shared.module';
import { testProduct, testPurchaseOrder, testSupplier } from '../purchase-test-data';
import { PurchaseFormComponent } from './purchase-form.component';

describe('PurchaseFormComponent', () => {
  let purchases: jasmine.SpyObj<PurchaseOrderService>;
  let suppliers: jasmine.SpyObj<SupplierService>;
  let products: jasmine.SpyObj<ProductService>;
  let router: Router;

  function create(id?: string, query: Record<string, string> = {}): ComponentFixture<PurchaseFormComponent> {
    TestBed.configureTestingModule({
      declarations: [PurchaseFormComponent],
      imports: [SharedModule, NoopAnimationsModule, RouterTestingModule],
      providers: [
        { provide: PurchaseOrderService, useValue: purchases },
        { provide: SupplierService, useValue: suppliers },
        { provide: ProductService, useValue: products },
        { provide: MatSnackBar, useValue: { open: jasmine.createSpy('open') } },
        { provide: ActivatedRoute, useValue: { snapshot: {
          paramMap: convertToParamMap(id ? { id } : {}), queryParamMap: convertToParamMap(query)
        } } }
      ]
    });
    router = TestBed.inject(Router);
    spyOn(router, 'navigate').and.resolveTo(true);
    const fixture = TestBed.createComponent(PurchaseFormComponent);
    fixture.detectChanges();
    return fixture;
  }

  function save(fixture: ComponentFixture<PurchaseFormComponent>): void {
    (fixture.nativeElement.querySelector('#save-purchase') as HTMLButtonElement).click();
    fixture.detectChanges();
  }

  beforeEach(() => {
    purchases = jasmine.createSpyObj<PurchaseOrderService>('PurchaseOrderService', ['get', 'create', 'update']);
    purchases.create.and.returnValue(of(testPurchaseOrder({ id: 12, status: 'DRAFT' })));
    suppliers = jasmine.createSpyObj<SupplierService>('SupplierService', ['list', 'get']);
    suppliers.get.and.returnValue(of(testSupplier));
    products = jasmine.createSpyObj<ProductService>('ProductService', ['list', 'get']);
    products.get.and.callFake(id => of(testProduct(id, { purchasePrice: id === 1 ? 6.5 : 2.25 })));
  });

  it('does not call the API while the order is incomplete', () => {
    const fixture = create();

    save(fixture);

    expect(purchases.create).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Le fournisseur est obligatoire.');
  });

  it('starts from the restock suggestion at the current costs, and saves a draft', () => {
    const fixture = create(undefined, { supplier: '4', products: '1:30,2:4' });
    const component = fixture.componentInstance;

    expect(component.lines.length).toBe(2);
    expect(component.lines[1].getRawValue().unitCost).toBe(2.25);
    expect(component.total).toBe(204);
    component.lines[0].controls.unitCost.setValue(6.2);
    component.form.controls.notes.setValue('  Livraison au dépôt ');
    save(fixture);

    expect(purchases.create).toHaveBeenCalledWith({
      supplierId: 4, expectedDate: null, notes: 'Livraison au dépôt',
      items: [{ productId: 1, quantity: 30, unitCost: 6.2 }, { productId: 2, quantity: 4, unitCost: 2.25 }]
    });
    expect(router.navigate).toHaveBeenCalledWith(['/purchases', 12]);
  });

  it('refuses the same product twice', () => {
    const fixture = create(undefined, { supplier: '4', products: '1:3' });
    fixture.componentInstance.addLine(testProduct(1), 2, 6.5);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Ce produit est déjà dans le bon de commande.');
    save(fixture);

    expect(purchases.create).not.toHaveBeenCalled();
  });

  it('changes a draft, and only a draft', () => {
    purchases.get.and.returnValue(of(testPurchaseOrder({ status: 'DRAFT' })));
    purchases.update.and.returnValue(of(testPurchaseOrder({ status: 'DRAFT' })));
    const fixture = create('9');

    save(fixture);

    expect(purchases.update).toHaveBeenCalledWith(9, jasmine.objectContaining({
      supplierId: 4, items: [{ productId: 1, quantity: 10, unitCost: 7.5 }, { productId: 2, quantity: 5, unitCost: 6 }]
    }));

    TestBed.resetTestingModule();
    purchases.get.and.returnValue(of(testPurchaseOrder({ status: 'SENT' })));
    const sent = create('9');
    expect(sent.nativeElement.textContent).toContain('Seul un brouillon peut être modifié');
  });
});
