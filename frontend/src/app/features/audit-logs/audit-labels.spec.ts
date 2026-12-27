import { ACTION_GROUPS, ENTITY_TYPES, actionLabel, actionTone, entityTypeLabel } from './audit-labels';

describe('audit labels', () => {
  describe('actionLabel', () => {
    it('translates the actions recorded by hand', () => {
      expect(actionLabel('LOGIN')).toBe('Connexion');
      expect(actionLabel('LOGIN_FAILED')).toBe('Échec de connexion');
      expect(actionLabel('LOGIN_BLOCKED')).toBe('Connexion bloquée');
      expect(actionLabel('CHANGE_POS_PIN')).toBe('Changement du code PIN de caisse');
      expect(actionLabel('POS_PIN_BLOCKED')).toBe('Code PIN bloqué');
      expect(actionLabel('CHANGE_PASSWORD')).toBe('Changement de mot de passe');
    });

    it('builds the label from the verb and the record', () => {
      expect(actionLabel('CREATE_ORDER')).toBe('Création de commande');
      expect(actionLabel('UPDATE_PRODUCT')).toBe('Modification de produit');
      expect(actionLabel('DELETE_CUSTOMER')).toBe('Suppression de client');
      expect(actionLabel('UPDATE_USER')).toBe('Modification d\'utilisateur');
      expect(actionLabel('UPDATE_COMPANY_SETTING')).toBe('Modification des paramètres de l\'entreprise');
    });

    it('still reads an action on a record it does not know', () => {
      expect(actionLabel('CREATE_STOCK_MOVEMENT')).toBe('Création stock movement');
    });

    it('shows an unknown action as it was sent', () => {
      expect(actionLabel('ARCHIVE_THING')).toBe('ARCHIVE_THING');
      expect(actionLabel('SOMETHING')).toBe('SOMETHING');
    });
  });

  describe('entityTypeLabel', () => {
    it('translates a type of record', () => {
      expect(entityTypeLabel('ORDER')).toBe('Commande');
      expect(entityTypeLabel('USER')).toBe('Utilisateur');
    });

    it('shows a dash without type and the raw value for an unknown one', () => {
      expect(entityTypeLabel(null)).toBe('—');
      expect(entityTypeLabel('WIDGET')).toBe('WIDGET');
    });
  });

  describe('actionTone', () => {
    it('colors creations, changes, deletions and refused logins', () => {
      expect(actionTone('CREATE_ORDER')).toBe('success');
      expect(actionTone('UPDATE_INVOICE')).toBe('warning');
      expect(actionTone('CHANGE_PASSWORD')).toBe('warning');
      expect(actionTone('DELETE_USER')).toBe('danger');
      expect(actionTone('LOGIN_FAILED')).toBe('danger');
      expect(actionTone('LOGIN_BLOCKED')).toBe('danger');
      expect(actionTone('POS_PIN_BLOCKED')).toBe('danger');
    });

    it('keeps a successful login discreet', () => {
      expect(actionTone('LOGIN')).toBe('muted');
      expect(actionTone('SOMETHING')).toBe('muted');
    });
  });

  describe('ACTION_GROUPS', () => {
    it('groups the account actions, then every verb on every type of record', () => {
      expect(ACTION_GROUPS.map(group => group.label)).toEqual(['Compte', 'Création', 'Modification', 'Suppression']);
      expect(ACTION_GROUPS[0].options.length).toBe(6);
      for (const group of ACTION_GROUPS.slice(1)) {
        expect(group.options.length).toBe(ENTITY_TYPES.length);
      }
      expect(ACTION_GROUPS[1].options).toContain({ value: 'CREATE_ORDER', label: 'Création de commande' });
    });
  });
});
