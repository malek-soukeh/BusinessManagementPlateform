/** French wording of the audit trail. Actions are built by the API from the route: CREATE_ORDER, UPDATE_PRODUCT... */

export interface Option {
  value: string;
  label: string;
}

export interface OptionGroup {
  label: string;
  options: Option[];
}

export type AuditTone = 'success' | 'warning' | 'danger' | 'muted';

/** Types of record that appear in the trail, with their French name. */
export const ENTITY_TYPES: Option[] = [
  { value: 'CUSTOMER', label: 'Client' },
  { value: 'PRODUCT', label: 'Produit' },
  { value: 'CATEGORY', label: 'Catégorie' },
  { value: 'ORDER', label: 'Commande' },
  { value: 'INVOICE', label: 'Facture' },
  { value: 'PAYMENT', label: 'Paiement' },
  { value: 'USER', label: 'Utilisateur' }
];

const ENTITY_PHRASES: Record<string, string> = {
  CUSTOMER: 'de client',
  PRODUCT: 'de produit',
  CATEGORY: 'de catégorie',
  ORDER: 'de commande',
  INVOICE: 'de facture',
  PAYMENT: 'de paiement',
  USER: 'd\'utilisateur'
};

const VERBS: Record<string, string> = {
  CREATE: 'Création',
  UPDATE: 'Modification',
  DELETE: 'Suppression'
};

const FIXED_ACTIONS: Record<string, string> = {
  LOGIN: 'Connexion',
  LOGIN_FAILED: 'Échec de connexion',
  CHANGE_PASSWORD: 'Changement de mot de passe'
};

/** "Création de commande" for CREATE_ORDER. An action this screen does not know is shown as sent. */
export function actionLabel(action: string): string {
  const fixed = FIXED_ACTIONS[action];
  if (fixed) {
    return fixed;
  }
  const separator = action.indexOf('_');
  const verb = separator > 0 ? VERBS[action.slice(0, separator)] : undefined;
  if (verb) {
    const entity = action.slice(separator + 1);
    return `${verb} ${ENTITY_PHRASES[entity] ?? entity.toLowerCase().replace(/_/g, ' ')}`;
  }
  return action;
}

export function entityTypeLabel(value: string | null): string {
  if (!value) {
    return '—';
  }
  return ENTITY_TYPES.find(type => type.value === value)?.label ?? value;
}

/** Color of the chip of an action: creations green, changes orange, deletions and refused logins red. */
export function actionTone(action: string): AuditTone {
  if (action === 'LOGIN_FAILED' || action.startsWith('DELETE_')) {
    return 'danger';
  }
  if (action === 'CHANGE_PASSWORD' || action.startsWith('UPDATE_')) {
    return 'warning';
  }
  if (action.startsWith('CREATE_')) {
    return 'success';
  }
  return 'muted';
}

/** Options of the action filter, grouped so that the list stays readable. */
export const ACTION_GROUPS: OptionGroup[] = [
  {
    label: 'Compte',
    options: ['LOGIN', 'LOGIN_FAILED', 'CHANGE_PASSWORD'].map(value => ({ value, label: actionLabel(value) }))
  },
  ...['CREATE', 'UPDATE', 'DELETE'].map(verb => ({
    label: VERBS[verb],
    options: ENTITY_TYPES.map(type => {
      const value = `${verb}_${type.value}`;
      return { value, label: actionLabel(value) };
    })
  }))
];
