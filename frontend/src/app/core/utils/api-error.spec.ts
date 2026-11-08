import { HttpErrorResponse } from '@angular/common/http';

import { translateApiError } from './api-messages';
import { apiErrorCode, extractErrorMessage } from './http-error.util';

const failure = (status: number, error: unknown) => new HttpErrorResponse({ status, error });

describe('apiErrorCode', () => {
  it('reads the code sent by the API', () => {
    expect(apiErrorCode(failure(409, { code: 'EMAIL_ALREADY_USED', message: 'x' }))).toBe('EMAIL_ALREADY_USED');
  });

  it('prefers the code to the message', () => {
    expect(apiErrorCode(failure(409, { code: 'CONFLICT', message: 'Email already in use: a@b.tn' }))).toBe('CONFLICT');
  });

  it('recognizes a known message sent without a code', () => {
    expect(apiErrorCode(failure(409, { message: 'Reference already in use: LAP-001' }))).toBe('REFERENCE_ALREADY_USED');
    expect(apiErrorCode(failure(409, { message: 'Category name already in use' }))).toBe('CATEGORY_NAME_ALREADY_USED');
  });

  it('is null for an unknown message, a body without message or something else than an HTTP error', () => {
    expect(apiErrorCode(failure(500, { message: 'Boom' }))).toBeNull();
    expect(apiErrorCode(failure(500, null))).toBeNull();
    expect(apiErrorCode(new Error('boom'))).toBeNull();
  });
});

describe('translateApiError', () => {
  it('uses the details of the message', () => {
    expect(translateApiError('EMAIL_ALREADY_USED', 'Email already in use: a@b.tn'))
      .toBe('L\'email a@b.tn est déjà utilisé.');
    expect(translateApiError('INVALID_ORDER_TRANSITION', 'Cannot change order status from SHIPPED to CANCELLED'))
      .toContain('expédiée');
  });

  it('still translates when the message changed and no longer matches', () => {
    expect(translateApiError('INSUFFICIENT_STOCK', 'Not enough items')).toBe('Stock insuffisant.');
    expect(translateApiError('EMAIL_ALREADY_USED', 'Another wording')).toBe('Cet email est déjà utilisé.');
    expect(translateApiError('USER_HAS_RECORDS', 'Another wording')).toContain('désactivez-le');
  });

  it('falls back on the message when the code has no sentence of its own', () => {
    expect(translateApiError('CONFLICT', 'Insufficient stock: available 2, requested change -5')).toContain('Stock insuffisant');
    expect(translateApiError(null, 'Category not found with id 9')).toContain('introuvable');
  });

  it('translates the errors of the password change', () => {
    expect(translateApiError('INVALID_CURRENT_PASSWORD', 'Current password is incorrect'))
      .toBe('Le mot de passe actuel est incorrect.');
    expect(translateApiError('NEW_PASSWORD_SAME_AS_CURRENT', 'anything')).toContain('différent');
  });

  it('translates a sort on an unknown column', () => {
    expect(translateApiError('INVALID_SORT_PROPERTY', 'Unknown sort property: foo'))
      .toBe('Tri impossible sur la colonne « foo ».');
    expect(translateApiError('INVALID_SORT_PROPERTY', 'Another wording')).toBe('Tri impossible sur cette colonne.');
  });

  it('translates the errors of the report period', () => {
    expect(translateApiError('INVALID_PERIOD', 'The start of the period (2026-05-01) is after its end (2026-04-01)'))
      .toBe('La date de début doit précéder la date de fin.');
    expect(translateApiError('PERIOD_TOO_LONG', 'The daily report covers at most 366 days, 400 asked'))
      .toBe('Période trop longue : 366 jours au maximum.');
    expect(translateApiError('PERIOD_TOO_LONG', 'The report covers at most 60 months, 61 asked'))
      .toBe('Période trop longue : 60 mois au maximum.');
    expect(translateApiError('PERIOD_TOO_LONG', 'Another wording')).toBe('Période trop longue pour ce rapport : réduisez-la.');
  });

  it('is null when neither the code nor the message is known', () => {
    expect(translateApiError('CONFLICT', 'Something new')).toBeNull();
    expect(translateApiError(undefined, 'Something new')).toBeNull();
  });
});

describe('extractErrorMessage with codes', () => {
  it('translates from the code', () => {
    expect(extractErrorMessage(failure(409, { code: 'CUSTOMER_INACTIVE', message: 'Customer is inactive' })))
      .toBe('Ce client est inactif.');
  });

  it('keeps the generic message of the status when nothing is known', () => {
    expect(extractErrorMessage(failure(404, { code: 'RESOURCE_NOT_FOUND', message: 'Category not found' })))
      .toContain('introuvable');
    expect(extractErrorMessage(failure(409, { code: 'CONFLICT', message: 'Something new' }), 'Échec.')).toBe('Échec.');
  });
});
