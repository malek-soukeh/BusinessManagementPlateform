import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { RouterTestingModule } from '@angular/router/testing';
import { of, throwError } from 'rxjs';

import { CompanySettings } from '../../core/models/company-settings.models';
import { CompanySettingsService } from '../../core/services/company-settings.service';
import { SharedModule } from '../../shared/shared.module';
import { CompanySettingsComponent } from './company-settings.component';

describe('CompanySettingsComponent', () => {
  const saved: CompanySettings = {
    name: 'TechDistrib SARL', address: '12 rue de Marseille, Tunis', taxNumber: '1234567/A/M/000',
    phone: '+216 71 000 000', email: null, bankAccount: '08 006 0123456789012 34', updatedAt: '2026-12-20T09:30:00Z'
  };
  let settings: jasmine.SpyObj<CompanySettingsService>;
  let snackBar: { open: jasmine.Spy };

  function create(): ComponentFixture<CompanySettingsComponent> {
    TestBed.configureTestingModule({
      declarations: [CompanySettingsComponent],
      imports: [SharedModule, NoopAnimationsModule, RouterTestingModule],
      providers: [
        { provide: CompanySettingsService, useValue: settings },
        { provide: MatSnackBar, useValue: snackBar }
      ]
    });
    const fixture = TestBed.createComponent(CompanySettingsComponent);
    fixture.detectChanges();
    return fixture;
  }

  function field(fixture: ComponentFixture<CompanySettingsComponent>, name: string): HTMLInputElement {
    return fixture.nativeElement.querySelector(`[formControlName="${name}"]`) as HTMLInputElement;
  }

  function type(fixture: ComponentFixture<CompanySettingsComponent>, name: string, value: string): void {
    const input = field(fixture, name);
    input.value = value;
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
  }

  function save(fixture: ComponentFixture<CompanySettingsComponent>): void {
    (fixture.nativeElement.querySelector('#save-company') as HTMLButtonElement).click();
    fixture.detectChanges();
  }

  function letterhead(fixture: ComponentFixture<CompanySettingsComponent>): string {
    return (fixture.nativeElement.querySelector('.letterhead') as HTMLElement).textContent ?? '';
  }

  beforeEach(() => {
    settings = jasmine.createSpyObj<CompanySettingsService>('CompanySettingsService', ['get', 'update']);
    snackBar = { open: jasmine.createSpy('open') };
  });

  it('shows the saved settings and the header they print', () => {
    settings.get.and.returnValue(of(saved));
    const fixture = create();

    expect(field(fixture, 'name').value).toBe('TechDistrib SARL');
    expect(field(fixture, 'email').value).toBe('');
    expect(letterhead(fixture)).toContain('Matricule fiscal : 1234567/A/M/000');
    expect(letterhead(fixture)).toContain('Tél. : +216 71 000 000');
    expect(fixture.nativeElement.textContent).toContain('Modifié le 20/12/2026');
  });

  it('follows the typing in the preview', () => {
    settings.get.and.returnValue(of({ ...saved, taxNumber: null }));
    const fixture = create();
    expect(letterhead(fixture)).not.toContain('Matricule fiscal');

    type(fixture, 'name', 'Info Plus');
    type(fixture, 'taxNumber', '7654321/B');

    expect(letterhead(fixture)).toContain('Info Plus');
    expect(letterhead(fixture)).toContain('Matricule fiscal : 7654321/B');
  });

  it('saves only what was typed and stays on the page', () => {
    settings.get.and.returnValue(of(saved));
    settings.update.and.returnValue(of({ ...saved, name: 'Info Plus', bankAccount: null, updatedAt: '2026-12-27T10:00:00Z' }));
    const fixture = create();

    type(fixture, 'name', '  Info Plus ');
    type(fixture, 'bankAccount', '   ');
    save(fixture);

    expect(settings.update).toHaveBeenCalledWith({
      name: 'Info Plus', address: '12 rue de Marseille, Tunis', taxNumber: '1234567/A/M/000',
      phone: '+216 71 000 000', email: null, bankAccount: null
    });
    expect(snackBar.open).toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Modifié le 27/12/2026');
  });

  it('asks for the company name and a valid e-mail before saving', () => {
    settings.get.and.returnValue(of(saved));
    const fixture = create();

    type(fixture, 'name', ' ');
    type(fixture, 'email', 'contact@');
    save(fixture);

    expect(settings.update).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Format d\'email invalide.');

    type(fixture, 'name', '');
    expect(fixture.nativeElement.textContent).toContain('La raison sociale est obligatoire.');
  });

  it('says when the settings cannot be loaded or saved', () => {
    settings.get.and.returnValue(of(saved));
    settings.update.and.returnValue(throwError(() => new HttpErrorResponse({ status: 500 })));
    const fixture = create();

    save(fixture);

    expect(fixture.nativeElement.querySelector('.form-error')?.textContent).toContain('Enregistrement impossible');
    expect((fixture.nativeElement.querySelector('#save-company') as HTMLButtonElement).disabled).toBeFalse();
  });

  it('shows an error instead of the form when loading fails', () => {
    settings.get.and.returnValue(throwError(() => new HttpErrorResponse({ status: 500 })));
    const fixture = create();

    expect(fixture.nativeElement.querySelector('form')).toBeNull();
    expect(fixture.nativeElement.querySelector('.load-error')).not.toBeNull();
  });
});
