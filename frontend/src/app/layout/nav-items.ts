import { Role } from '../core/models/auth.models';

export type NavGroupLabel = 'Gestion' | 'Achats' | 'Ventes' | 'Administration';

export interface NavItem {
  label: string;
  icon: string;
  route: string;
  roles: Role[];
  /** Section of the menu; none for the dashboard, shown first. */
  group?: NavGroupLabel;
  /** The page does not exist yet: the item is shown greyed out. Remove the flag when the module is built. */
  comingSoon?: boolean;
}

/** Everyone but the courier and the cashier, who only have their own page. */
const STAFF: Role[] = ['ADMIN', 'MANAGER', 'EMPLOYEE'];
const MANAGEMENT: Role[] = ['ADMIN', 'MANAGER'];

/** The menu, following the role matrix of the specification. */
export const NAV_ITEMS: NavItem[] = [
  { label: 'Tableau de bord', icon: 'space_dashboard', route: '/dashboard', roles: STAFF },
  { label: 'Clients', icon: 'people', route: '/customers', roles: STAFF, group: 'Gestion' },
  { label: 'Produits', icon: 'inventory_2', route: '/products', roles: STAFF, group: 'Gestion' },
  { label: 'Catégories', icon: 'category', route: '/categories', roles: MANAGEMENT, group: 'Gestion' },
  { label: 'Stock', icon: 'warehouse', route: '/inventory', roles: STAFF, group: 'Gestion' },
  { label: 'Réapprovisionnement', icon: 'production_quantity_limits', route: '/restock', roles: MANAGEMENT, group: 'Gestion' },
  { label: 'Bons de commande', icon: 'local_shipping', route: '/purchases', roles: MANAGEMENT, group: 'Achats' },
  { label: 'Fournisseurs', icon: 'storefront', route: '/suppliers', roles: MANAGEMENT, group: 'Achats' },
  { label: 'Caisse', icon: 'point_of_sale', route: '/pos', roles: ['ADMIN', 'MANAGER', 'CASHIER'], group: 'Ventes' },
  { label: 'Devis', icon: 'request_quote', route: '/quotes', roles: STAFF, group: 'Ventes' },
  { label: 'Commandes', icon: 'shopping_cart', route: '/orders', roles: STAFF, group: 'Ventes' },
  { label: 'Livraisons', icon: 'route', route: '/deliveries', roles: ['ADMIN', 'MANAGER', 'COURIER'], group: 'Ventes' },
  { label: 'Factures', icon: 'receipt_long', route: '/invoices', roles: STAFF, group: 'Ventes' },
  { label: 'Rapports', icon: 'bar_chart', route: '/reports', roles: MANAGEMENT, group: 'Ventes' },
  { label: 'Entreprise', icon: 'business', route: '/company-settings', roles: ['ADMIN'], group: 'Administration' },
  { label: 'Utilisateurs', icon: 'manage_accounts', route: '/users', roles: ['ADMIN'], group: 'Administration' },
  { label: 'Journal d\'audit', icon: 'history', route: '/audit-logs', roles: MANAGEMENT, group: 'Administration' }
];

export interface NavGroup {
  label: NavGroupLabel | null;
  items: NavItem[];
}

/** The menu entries a role is allowed to see. Nobody logged in sees nothing. */
export function visibleNavItems(role: Role | null): NavItem[] {
  return role === null ? [] : NAV_ITEMS.filter(item => item.roles.includes(role));
}

/** The visible entries grouped by section, in the menu order; a section without entry is left out. */
export function visibleNavGroups(role: Role | null): NavGroup[] {
  const groups: NavGroup[] = [];
  for (const item of visibleNavItems(role)) {
    const label = item.group ?? null;
    const last = groups[groups.length - 1];
    if (last && last.label === label) {
      last.items.push(item);
    } else {
      groups.push({ label, items: [item] });
    }
  }
  return groups;
}

export const ROLE_LABELS: Record<Role, string> = {
  ADMIN: 'Administrateur',
  MANAGER: 'Manager',
  EMPLOYEE: 'Employé',
  COURIER: 'Livreur',
  CASHIER: 'Caissier'
};
