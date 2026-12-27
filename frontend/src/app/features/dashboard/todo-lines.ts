import { Params } from '@angular/router';

import { TodoCode, TodoItem } from '../../core/models/todo.models';

/** A line of the « À faire » card, ready to show. */
export interface TodoLine {
  code: TodoCode;
  icon: string;
  text: string;
  tone: 'danger' | 'warning' | 'info';
  link: string | null;
  queryParams: Params | null;
}

interface Definition {
  icon: string;
  tone: TodoLine['tone'];
  one: string;
  many: (count: number) => string;
  /** The pages to open, the first one the role may open; with their filter. */
  routes: { route: string; queryParams?: Params }[];
}

const DEFINITIONS: Record<TodoCode, Definition> = {
  FAILED_DELIVERIES: {
    icon: 'local_shipping', tone: 'danger',
    one: 'livraison échouée à replanifier avant son annulation',
    many: n => `${n} livraisons échouées à replanifier avant leur annulation`,
    routes: [{ route: '/deliveries' }]
  },
  LOW_STOCK: {
    icon: 'production_quantity_limits', tone: 'danger',
    one: 'produit sous le stock minimum', many: n => `${n} produits sous le stock minimum`,
    routes: [{ route: '/restock' }, { route: '/products', queryParams: { lowStock: 'true' } }]
  },
  ORDERS_TO_CONFIRM: {
    icon: 'shopping_cart', tone: 'warning',
    one: 'commande à confirmer', many: n => `${n} commandes à confirmer`,
    routes: [{ route: '/orders', queryParams: { status: 'PENDING' } }]
  },
  LATE_PURCHASE_ORDERS: {
    icon: 'schedule', tone: 'warning',
    one: 'bon de commande en retard chez le fournisseur', many: n => `${n} bons de commande en retard chez les fournisseurs`,
    routes: [{ route: '/purchases' }]
  },
  CASH_TO_COLLECT: {
    icon: 'payments', tone: 'warning',
    one: 'livreur a des encaissements à remettre', many: n => `${n} livreurs ont des encaissements à remettre`,
    routes: [{ route: '/deliveries/cash' }]
  },
  UNPAID_INVOICES: {
    icon: 'receipt_long', tone: 'info',
    one: 'facture à encaisser', many: n => `${n} factures à encaisser`,
    routes: [{ route: '/invoices', queryParams: { status: 'ISSUED' } }]
  },
  EXPIRING_QUOTES: {
    icon: 'request_quote', tone: 'info',
    one: 'devis envoyé expire dans les 3 jours', many: n => `${n} devis envoyés expirent dans les 3 jours`,
    routes: [{ route: '/quotes', queryParams: { status: 'SENT' } }]
  }
};

/**
 * The lines of the card, in the order of the API (the most pressing first). A code this screen does not know is
 * left out; a page the role may not open gives no link.
 */
export function todoLines(items: TodoItem[], canOpen: (route: string) => boolean): TodoLine[] {
  return items.flatMap(item => {
    const definition = DEFINITIONS[item.code];
    if (!definition) {
      return [];
    }
    const target = definition.routes.find(candidate => canOpen(candidate.route.split('/').slice(0, 2).join('/')));
    return [{
      code: item.code,
      icon: definition.icon,
      tone: definition.tone,
      text: item.count === 1 ? `1 ${definition.one}` : definition.many(item.count),
      link: target?.route ?? null,
      queryParams: target?.queryParams ?? null
    }];
  });
}
