import { NAV_ITEMS, visibleNavGroups, visibleNavItems } from './nav-items';

describe('visibleNavItems', () => {
  const labels = (role: Parameters<typeof visibleNavItems>[0]) => visibleNavItems(role).map(item => item.label);

  it('gives an administrator the whole menu', () => {
    expect(visibleNavItems('ADMIN').length).toBe(NAV_ITEMS.length);
    expect(labels('ADMIN')).toContain('Utilisateurs');
  });

  it('hides the users from a manager but keeps the categories', () => {
    expect(labels('MANAGER')).toContain('Catégories');
    expect(labels('MANAGER')).not.toContain('Utilisateurs');
  });

  it('keeps an employee away from the categories and the users', () => {
    expect(labels('EMPLOYEE')).toEqual(
      ['Tableau de bord', 'Clients', 'Produits', 'Stock', 'Devis', 'Commandes', 'Factures']);
  });

  it('gives the reports and the audit log to the management only', () => {
    for (const role of ['ADMIN', 'MANAGER'] as const) {
      expect(labels(role)).toContain('Rapports');
      expect(labels(role)).toContain('Journal d\'audit');
    }
    expect(labels('EMPLOYEE')).not.toContain('Rapports');
    expect(labels('EMPLOYEE')).not.toContain('Journal d\'audit');
  });

  it('gives a courier his deliveries only', () => {
    expect(labels('COURIER')).toEqual(['Livraisons']);
  });

  it('gives a cashier the cash register only', () => {
    expect(labels('CASHIER')).toEqual(['Caisse']);
  });

  it('shows nothing when nobody is logged in', () => {
    expect(visibleNavItems(null)).toEqual([]);
  });

  it('groups the entries by section for the menu', () => {
    const groups = (role: Parameters<typeof visibleNavGroups>[0]) =>
      visibleNavGroups(role).map(group => `${group.label ?? '-'}: ${group.items.map(item => item.label).join(', ')}`);

    expect(groups('ADMIN')).toEqual([
      '-: Tableau de bord',
      'Gestion: Clients, Produits, Catégories, Stock, Réapprovisionnement',
      'Achats: Bons de commande, Fournisseurs',
      'Ventes: Caisse, Devis, Commandes, Livraisons, Factures, Rapports',
      'Administration: Entreprise, Utilisateurs, Journal d\'audit'
    ]);
    expect(groups('EMPLOYEE')).toEqual([
      '-: Tableau de bord',
      'Gestion: Clients, Produits, Stock',
      'Ventes: Devis, Commandes, Factures'
    ]);
  });
});
