import { ORDER_STATUS_LABELS } from '../../core/models/order.models';
import { PURCHASE_STATUS_LABELS } from '../../core/models/purchase.models';
import { QUOTE_STATUS_LABELS } from '../../core/models/quote.models';

/** French wording of the audit trail. Actions are built by the API from the route: CREATE_ORDER, UPDATE_PRODUCT... */

export interface Option {
  value: string;
  label: string;
}

export interface OptionGroup {
  label: string;
  options: Option[];
}

const STATUS_LABELS: Record<string, Record<string, string>> = {
  ORDER: ORDER_STATUS_LABELS,
  QUOTE: QUOTE_STATUS_LABELS,
  PURCHASE_ORDER: PURCHASE_STATUS_LABELS
};

const ACTIVITY_LABELS: Record<string, string> = { ACTIVE: 'Actif', INACTIVE: 'Inactif' };

const ACTION_DETAILS: Record<string, string> = {
  delivery: 'Livreur affecté',
  start: 'Départ en livraison',
  complete: 'Livrée',
  fail: 'Échec de livraison',
  cancel: 'Annulation',
  extend: 'Validité prolongée',
  'delivery-failure': 'Échec de livraison',
  refusal: 'Refus partiel',
  activate: 'Réactivation'
};

/**
 * What an update changed: "Nouveau statut : Confirmée" for a change of status ("status=CONFIRMED"), the move
 * of a delivery; null for any other entry.
 */
export function changeLabel(entityType: string | null, details: string | null): string | null {
  const status = /^status=(\w+)$/.exec(details ?? '')?.[1];
  if (!status) {
    return ACTION_DETAILS[details ?? ''] ?? null;
  }
  return `Nouveau statut : ${STATUS_LABELS[entityType ?? '']?.[status] ?? ACTIVITY_LABELS[status] ?? status}`;
}

export type AuditTone = 'success' | 'warning' | 'danger' | 'muted';

/** Types of record that appear in the trail, with their French name. */
export const ENTITY_TYPES: Option[] = [
  { value: 'CUSTOMER', label: 'Client' },
  { value: 'PRODUCT', label: 'Produit' },
  { value: 'CATEGORY', label: 'Catégorie' },
  { value: 'QUOTE', label: 'Devis' },
  { value: 'ORDER', label: 'Commande' },
  { value: 'DELIVERY', label: 'Livraison' },
  { value: 'SALE', label: 'Vente en caisse' },
  { value: 'INVOICE', label: 'Facture' },
  { value: 'PAYMENT', label: 'Paiement' },
  { value: 'CREDIT_NOTE', label: 'Avoir' },
  { value: 'HANDOVER', label: 'Remise d\'encaissements' },
  { value: 'SUPPLIER', label: 'Fournisseur' },
  { value: 'PURCHASE_ORDER', label: 'Bon de commande' },
  { value: 'RECEPTION', label: 'Réception fournisseur' },
  { value: 'COMPANY_SETTING', label: 'Paramètres de l\'entreprise' },
  { value: 'USER', label: 'Utilisateur' }
];

const ENTITY_PHRASES: Record<string, string> = {
  CUSTOMER: 'de client',
  PRODUCT: 'de produit',
  CATEGORY: 'de catégorie',
  QUOTE: 'de devis',
  ORDER: 'de commande',
  DELIVERY: 'de livraison',
  SALE: 'de vente en caisse',
  INVOICE: 'de facture',
  PAYMENT: 'de paiement',
  CREDIT_NOTE: 'd\'avoir',
  HANDOVER: 'de remise d\'encaissements',
  SUPPLIER: 'de fournisseur',
  PURCHASE_ORDER: 'de bon de commande',
  RECEPTION: 'de réception fournisseur',
  COMPANY_SETTING: 'des paramètres de l\'entreprise',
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
  LOGIN_BLOCKED: 'Connexion bloquée',
  CHANGE_POS_PIN: 'Changement du code PIN de caisse',
  POS_PIN_BLOCKED: 'Code PIN bloqué',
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
  if (['LOGIN_FAILED', 'LOGIN_BLOCKED', 'POS_PIN_BLOCKED'].includes(action) || action.startsWith('DELETE_')) {
    return 'danger';
  }
  if (action === 'CHANGE_PASSWORD' || action === 'CHANGE_POS_PIN' || action.startsWith('UPDATE_')) {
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
    options: ['LOGIN', 'LOGIN_FAILED', 'LOGIN_BLOCKED', 'CHANGE_PASSWORD', 'CHANGE_POS_PIN', 'POS_PIN_BLOCKED'].map(value => ({ value, label: actionLabel(value) }))
  },
  ...['CREATE', 'UPDATE', 'DELETE'].map(verb => ({
    label: VERBS[verb],
    options: ENTITY_TYPES.map(type => {
      const value = `${verb}_${type.value}`;
      return { value, label: actionLabel(value) };
    })
  }))
];
