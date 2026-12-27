import { ApiErrorCode } from '../models/api-error.models';

/**
 * French translation of the errors sent by the API.
 *
 * Every business error has a stable `code`: it selects the French sentence. The English `message`
 * only fills the details (name, amount, status...). When the code is missing (old backend, unit test)
 * the sentence is found from the English message, and `apiErrorCode` derives the code the same way.
 * An error added on the backend must be added here too, otherwise a generic French message is shown.
 */

const STATUS_LABELS: Record<string, string> = {
  PENDING: 'en attente',
  CONFIRMED: 'confirmée',
  SHIPPED: 'expédiée',
  DELIVERED: 'livrée',
  CANCELLED: 'annulée',
  DRAFT: 'brouillon',
  ISSUED: 'émise',
  PAID: 'payée'
};

const status = (value: string) => STATUS_LABELS[value] ?? value;

/** A quote is masculine: « un devis envoyé ». */
const QUOTE_STATUS_LABELS: Record<string, string> = {
  DRAFT: 'brouillon',
  SENT: 'envoyé',
  ACCEPTED: 'accepté',
  REJECTED: 'refusé',
  EXPIRED: 'expiré',
  CONVERTED: 'transformé en commande'
};

const quoteStatus = (value: string) => QUOTE_STATUS_LABELS[value] ?? value;

/** The API writes dates as yyyy-MM-dd: they are shown as dd/MM/yyyy. */
const isoDate = (value: string) => value.split('-').reverse().join('/');

/** The API writes amounts the English way (1234.500): they are shown the French way (1 234,500). */
const money = (value: string) => {
  const amount = Number(value);
  return Number.isFinite(amount)
    ? amount.toLocaleString('fr-FR', { minimumFractionDigits: 3, maximumFractionDigits: 3 })
    : value;
};

/**
 * [code, pattern of the English message, French sentence from the captured details,
 *  French sentence when the details are not available (optional when the sentence has no detail)].
 */
type Rule = [ApiErrorCode, RegExp, (...groups: string[]) => string, string?];

const RULES: Rule[] = [
  // Authentication and rights
  ['INVALID_CREDENTIALS', /^Invalid credentials or inactive account$/, () => 'Email ou mot de passe incorrect, ou compte désactivé.'],
  ['TOO_MANY_LOGIN_ATTEMPTS', /^Too many failed logins: try again in (\d+) minutes$/,
    minutes => `Trop d'essais de connexion manqués. Réessayez dans ${minutes} minute${Number(minutes) > 1 ? 's' : ''}.`,
    'Trop d\'essais de connexion manqués. Réessayez dans quelques minutes.'],
  ['UNAUTHENTICATED', /^Authentication required/, () => 'Votre session a expiré. Veuillez vous reconnecter.'],
  ['ACCESS_DENIED', /^Access denied/, () => 'Vous n\'avez pas les droits nécessaires pour cette action.'],

  // Generic
  ['MALFORMED_REQUEST', /^Malformed or missing request body$/, () => 'La requête envoyée est invalide.'],
  ['DATA_INTEGRITY_VIOLATION', /^Data integrity violation$/,
    () => 'Opération impossible : ces données sont liées à d\'autres enregistrements.'],
  ['INVALID_PARAMETER', /^Invalid value for parameter '(.+)'$/, name => `Valeur invalide pour le paramètre « ${name} ».`,
    'Une valeur envoyée est invalide.'],
  ['INVALID_SORT_PROPERTY', /^Unknown sort property: (.+)$/, name => `Tri impossible sur la colonne « ${name} ».`,
    'Tri impossible sur cette colonne.'],
  ['CONCURRENT_MODIFICATION', /modified by someone else/,
    () => 'Cet élément a été modifié entre-temps : rechargez la page et réessayez.'],
  ['RESOURCE_NOT_FOUND', /^(\w+) not found with id (\d+)$/, () => 'Élément introuvable : il a peut-être été supprimé.'],

  // Categories
  ['CATEGORY_NAME_ALREADY_USED', /^Category name already in use(?:: (.+))?$/,
    name => `Le nom de catégorie « ${name} » est déjà utilisé.`, 'Ce nom de catégorie est déjà utilisé.'],
  ['CATEGORY_HAS_SUBCATEGORIES', /^Category has sub-categories/,
    () => 'Cette catégorie contient des sous-catégories : supprimez-les ou déplacez-les d\'abord.'],
  ['CATEGORY_USED_BY_PRODUCTS', /^Category is used by products/,
    () => 'Cette catégorie est utilisée par des produits : elle ne peut pas être supprimée.'],
  ['CATEGORY_IN_USE', /^Category is in use/, () => 'Cette catégorie est utilisée : elle ne peut pas être supprimée.'],
  ['PARENT_CATEGORY_NOT_FOUND', /^Parent category not found/, () => 'La catégorie parente n\'existe plus.'],
  ['CATEGORY_CYCLE', /^A category cannot be its own parent/,
    () => 'Une catégorie ne peut pas être sa propre parente ni celle d\'une de ses sous-catégories.'],

  // Customers and users
  ['EMAIL_ALREADY_USED', /^Email already in use(?:: (.+))?$/,
    email => `L'email ${email} est déjà utilisé.`, 'Cet email est déjà utilisé.'],
  ['TAX_NUMBER_ALREADY_USED', /^Tax number already in use(?:: (.+))?$/,
    tax => `Le matricule fiscal ${tax} est déjà utilisé.`, 'Ce matricule fiscal est déjà utilisé.'],
  ['CUSTOMER_INACTIVE', /^Customer is inactive/, () => 'Ce client est inactif.'],

  // Products and stock
  ['REFERENCE_ALREADY_USED', /^Reference already in use(?:: (.+))?$/,
    ref => `La référence ${ref} est déjà utilisée.`, 'Cette référence est déjà utilisée.'],
  ['BARCODE_ALREADY_USED', /^Barcode already in use(?:: (.+))?$/,
    code => `Le code-barres ${code} est déjà utilisé par un autre produit.`, 'Ce code-barres est déjà utilisé par un autre produit.'],
  ['PRODUCT_INACTIVE', /^Product is inactive(?:: (.+))?$/,
    ref => `Le produit ${ref} est inactif.`, 'Ce produit est inactif.'],
  ['INSUFFICIENT_STOCK', /^Insufficient stock for (.+): available (-?\d+), requested (\d+)$/,
    (ref, available, requested) => `Stock insuffisant pour ${ref} : ${available} disponible(s), ${requested} demandé(s).`,
    'Stock insuffisant.'],
  ['INSUFFICIENT_STOCK', /^Insufficient stock: available (-?\d+), requested change (-?\d+)$/,
    (available, change) => `Stock insuffisant : ${available} disponible(s), variation demandée ${change}.`,
    'Stock insuffisant.'],

  // Quotes
  ['DUPLICATE_QUOTE_PRODUCT', /^Product appears more than once in the quote/,
    () => 'Un même produit apparaît plusieurs fois dans le devis.'],
  ['QUOTE_NOT_MODIFIABLE', /^Only DRAFT quotes can be modified, current status: (\w+)$/,
    current => `Seul un devis en brouillon peut être modifié (statut actuel : ${quoteStatus(current)}).`,
    'Seul un devis en brouillon peut être modifié.'],
  ['INVALID_QUOTE_TRANSITION', /^Cannot change quote status from (\w+) to (\w+)$/,
    (from, to) => `Impossible de passer un devis de « ${quoteStatus(from)} » à « ${quoteStatus(to)} ».`,
    'Ce changement de statut du devis n\'est pas autorisé.'],
  ['QUOTE_NOT_CONVERTIBLE', /^Only SENT or ACCEPTED quotes can be turned into an order, current status: (\w+)$/,
    current => `Seul un devis envoyé ou accepté peut devenir une commande (statut actuel : ${quoteStatus(current)}).`,
    'Seul un devis envoyé ou accepté peut devenir une commande.'],
  ['QUOTE_EXPIRED', /^Quote (\S+) expired on (\d{4}-\d{2}-\d{2})$/,
    (quote, date) => `Le devis ${quote} a expiré le ${isoDate(date)} : préparez un nouveau devis.`,
    'Ce devis a expiré : préparez un nouveau devis.'],
  ['QUOTE_VALIDITY_BEFORE_ISSUE_DATE', /^The validity date cannot be before the issue date/,
    () => 'La date de validité ne peut pas être antérieure à la date du devis.'],
  ['QUOTE_NOT_EXTENDABLE', /^Cannot extend a quote with status/,
    () => 'Ce devis a déjà reçu une réponse : dupliquez-le pour faire une nouvelle offre.'],

  // Orders
  ['DUPLICATE_ORDER_PRODUCT', /^Product appears more than once in the order/,
    () => 'Un même produit apparaît plusieurs fois dans la commande.'],
  ['ORDER_NOT_MODIFIABLE', /^Only PENDING orders can be modified, current status: (\w+)$/,
    current => `Seules les commandes en attente peuvent être modifiées (statut actuel : ${status(current)}).`,
    'Seules les commandes en attente peuvent être modifiées.'],
  ['INVALID_ORDER_TRANSITION', /^Cannot change order status from (\w+) to (\w+)$/,
    (from, to) => `Impossible de passer une commande de « ${status(from)} » à « ${status(to)} ».`,
    'Ce changement de statut de la commande n\'est pas autorisé.'],
  ['ORDER_HAS_ACTIVE_INVOICE', /^Cannot cancel order (.+): it has an active invoice/,
    order => `Impossible d'annuler la commande ${order} : annulez d'abord sa facture.`,
    'Impossible d\'annuler cette commande : annulez d\'abord sa facture.'],

  // Deliveries
  ['ORDER_NOT_DELIVERABLE', /^Only CONFIRMED or SHIPPED orders can be given to a courier, current status: (\w+)$/,
    current => `Seule une commande confirmée ou expédiée peut être confiée à un livreur (statut actuel : ${status(current)}).`,
    'Seule une commande confirmée ou expédiée peut être confiée à un livreur.'],
  ['INVALID_COURIER', /^Not an active courier/, () => 'Cette personne n\'est pas un livreur actif : choisissez-en un autre.'],
  ['DELIVERY_ADDRESS_REQUIRED', /^The customer has no address/,
    () => 'Le client n\'a pas d\'adresse : indiquez l\'adresse de livraison.'],

  // Purchases
  ['SUPPLIER_INACTIVE', /^Supplier is inactive(?:: (.+))?$/,
    name => `Le fournisseur ${name} est inactif : réactivez-le ou choisissez-en un autre.`, 'Ce fournisseur est inactif.'],
  ['DUPLICATE_PURCHASE_PRODUCT', /^Product appears more than once in the purchase order/,
    () => 'Un produit apparaît deux fois : regroupez les quantités sur une seule ligne.'],
  ['PURCHASE_ORDER_NOT_MODIFIABLE', /^Only DRAFT purchase orders can be modified/,
    () => 'Seul un brouillon peut être modifié : le fournisseur a déjà ce bon de commande.'],
  ['INVALID_PURCHASE_TRANSITION', /^Cannot change a purchase order from/,
    () => 'Ce changement n\'est plus possible : le bon de commande a changé entre-temps. La page est à jour.'],
  ['PURCHASE_ORDER_NOT_RECEIVABLE', /^Only a SENT or PARTIALLY_RECEIVED purchase order can be received/,
    () => 'Ce bon de commande ne peut pas être réceptionné : il doit être envoyé et pas encore soldé.'],
  ['RECEIVED_QUANTITY_TOO_HIGH', /^Cannot receive (\d+) of (.+): (\d+) left$/,
    (quantity, ref, left) => `${quantity} × ${ref} : il n'en reste que ${left} à recevoir.`],
  ['NOTHING_RECEIVED', /^Nothing received/, () => 'Indiquez au moins une quantité reçue.'],

  // Sales at the counter
  ['SALE_TOTAL_CHANGED', /^The total of the sale is/,
    () => 'Un prix a changé : le panier est à jour. Vérifiez le nouveau total avec le client, puis encaissez.'],
  ['CASH_RECEIVED_TOO_LOW', /^The cash received is less than the total/,
    () => 'Le montant reçu est inférieur au total à payer.'],
  ['SALE_ALREADY_CANCELLED', /^The sale is already cancelled/, () => 'Cette vente est déjà annulée.'],
  ['SALE_CANCEL_NOT_ALLOWED', /^A cashier can only cancel his own sales of the day/,
    () => 'Un caissier n\'annule que ses propres ventes du jour. Pour une autre, demandez à un responsable.'],
  ['APPROVAL_REQUIRED', /^A manager and his PIN are required/, () => 'Un responsable doit choisir son nom et taper son code PIN.'],
  ['INVALID_POS_PIN', /^Wrong PIN/, () => 'Code PIN incorrect.'],
  ['TOO_MANY_PIN_ATTEMPTS', /^Too many wrong PINs: try again in (\d+) minutes$/,
    minutes => `Trop de codes PIN faux : celui de ce responsable est bloqué ${minutes} minute${Number(minutes) > 1 ? 's' : ''}.`,
    'Trop de codes PIN faux : celui de ce responsable est bloqué quelques minutes.'],
  ['DISCOUNT_ABOVE_LIMIT', /^A discount of (.+) % needs a manager: (.+) % at most$/,
    (rate, max) => `Une remise de ${rate} % demande un responsable : ${max} % au plus.`,
    'Cette remise demande un responsable.'],
  ['PAYMENTS_DO_NOT_MATCH_TOTAL', /^The payments add up to/,
    () => 'Les paiements ne correspondent pas au total : reprenez l\'encaissement.'],

  // Invoices and payments
  ['ORDER_NOT_INVOICEABLE', /^Cannot invoice an order with status (\w+)/,
    current => `Une commande ${status(current)} ne peut pas être facturée : elle doit être confirmée, expédiée ou livrée.`,
    'Cette commande ne peut pas être facturée : elle doit être confirmée, expédiée ou livrée.'],
  ['ORDER_ALREADY_INVOICED', /^Order already invoiced(?:: (.+))?$/,
    order => `La commande ${order} est déjà facturée.`, 'Cette commande est déjà facturée.'],
  ['DISCOUNT_EXCEEDS_TOTAL', /^Discount cannot exceed the order total(?:: (.+))?$/,
    total => `La remise ne peut pas dépasser le total de la commande (${money(total)} TND).`,
    'La remise ne peut pas dépasser le total de la commande.'],
  ['INVOICE_NOT_CANCELLABLE', /^Cannot cancel an invoice with status (\w+)$/,
    current => `Une facture ${status(current)} ne peut pas être annulée.`, 'Cette facture ne peut pas être annulée.'],
  ['INVOICE_HAS_PAYMENTS', /^Cannot cancel an invoice that already has payments/,
    () => 'Cette facture a reçu des paiements : annulez-les d\'abord, ou enregistrez un retour si la commande est livrée.'],
  ['INVOICE_HAS_CREDIT_NOTES', /^Cannot cancel an invoice that has credit notes/,
    () => 'Cette facture a déjà un avoir : enregistrez le retour des articles restants.'],
  ['INVOICE_NOT_CREDITABLE', /^Only an active invoice of a delivered order can be credited/,
    () => 'Un retour n\'est possible que sur la facture d\'une commande livrée.'],
  ['RETURN_QUANTITY_TOO_HIGH', /^Cannot return (\d+) of (.+): (\d+) left$/,
    (_quantity, reference, left) => `${reference} : il ne reste que ${left} unité(s) à retourner.`,
    'La quantité retournée dépasse ce qui reste à retourner.'],
  ['REFUND_METHOD_REQUIRED', /^The customer must be given back/,
    () => 'De l\'argent doit être rendu au client : choisissez le mode de remboursement.'],
  ['INVOICE_HAS_REFUNDS', /^A credit note already gave money back/,
    () => 'Un avoir a déjà remboursé le client sur cette facture : le paiement ne peut plus être annulé.'],
  ['PAYMENT_ALREADY_CANCELLED', /^The payment is already cancelled/, () => 'Ce paiement est déjà annulé.'],
  ['PAYMENT_OF_COUNTER_SALE', /^The payment of a counter sale/,
    () => 'C\'est une vente en caisse : annulez la vente depuis la page « Ventes » de la caisse.'],
  ['INVOICE_NOT_PAYABLE', /^Cannot register a payment on an invoice with status (\w+)$/,
    current => `Impossible d'enregistrer un paiement sur une facture ${status(current)}.`,
    'Impossible d\'enregistrer un paiement sur cette facture.'],
  ['PAYMENT_MUST_SETTLE', /^A payment must settle the invoice: (.+) left on invoice (.+)$/,
    (left, invoice) => `Le paiement doit régler toute la facture ${invoice} : ${money(left)} TND.`,
    'Le paiement doit régler toute la facture.'],
  ['PAYMENT_BEFORE_INVOICE', /^Payment date cannot be before the issue date of the invoice: (\d{4}-\d{2}-\d{2})$/,
    date => `Le paiement ne peut pas être antérieur à la facture, émise le ${isoDate(date)}.`,
    'Le paiement ne peut pas être antérieur à la date de la facture.'],

  // Deliveries
  ['ORDER_NOT_DELIVERED', /^The order (.+) is not delivered$/,
    order => `La commande ${order} n'est pas encore livrée.`, 'Cette commande n\'est pas encore livrée.'],
  ['DELIVERY_NOT_INVOICED', /^The order (.+) has no invoice$/,
    order => `La commande ${order} n'a pas de facture : demandez au responsable de la créer.`,
    'Cette commande n\'a pas de facture : demandez au responsable de la créer.'],
  ['DELIVERY_NOT_ON_THE_WAY', /^Only a delivery on the way can be partly refused/,
    () => 'Un refus partiel s\'enregistre pendant la livraison, une fois parti.'],
  ['REFUSAL_AFTER_INVOICE', /^The order (.+) is already invoiced: deliver it/,
    order => `La commande ${order} est déjà facturée : marquez-la livrée, puis enregistrez un retour.`,
    'Cette commande est déjà facturée : marquez-la livrée, puis enregistrez un retour.'],
  ['REFUSAL_QUANTITY_TOO_HIGH', /^Cannot refuse (\d+) of (.+): (\d+) delivered$/,
    (_refused, reference, delivered) => `${reference} : seulement ${delivered} unité(s) à livrer.`,
    'La quantité refusée dépasse la quantité livrée.'],
  ['REFUSAL_OF_EVERYTHING', /^Everything is refused/,
    () => 'Tout est refusé : signalez plutôt « Livraison impossible ».'],
  ['NOTHING_TO_HAND_OVER', /has nothing to hand over$/, () => 'Ce livreur n\'a rien à remettre.'],
  ['HANDOVER_OUTDATED', /^The amounts to hand over changed/,
    () => 'Les montants ont changé entre-temps : vérifiez-les, puis recommencez.'],
  ['HANDOVER_NOTE_REQUIRED', /needs a note$/, () => 'Expliquez l\'écart de caisse dans la note.'],

  // Users
  ['CANNOT_CHANGE_OWN_EMAIL', /^You cannot change your own email$/, () => 'Vous ne pouvez pas modifier votre propre email.'],
  ['CANNOT_CHANGE_OWN_ROLE', /^You cannot change your own role$/, () => 'Vous ne pouvez pas modifier votre propre rôle.'],
  ['CANNOT_DEACTIVATE_OWN_ACCOUNT', /^You cannot deactivate your own account$/,
    () => 'Vous ne pouvez pas désactiver votre propre compte.'],
  ['CANNOT_DELETE_OWN_ACCOUNT', /^You cannot delete your own account$/,
    () => 'Vous ne pouvez pas supprimer votre propre compte.'],
  ['USER_HAS_RECORDS', /^User is linked to existing records/,
    () => 'Cet utilisateur est lié à des enregistrements : désactivez-le plutôt.'],

  // Password change
  ['INVALID_CURRENT_PASSWORD', /^Current password is incorrect/, () => 'Le mot de passe actuel est incorrect.'],
  ['NEW_PASSWORD_SAME_AS_CURRENT', /^The new password must be different/,
    () => 'Le nouveau mot de passe doit être différent de l\'actuel.'],

  // Reports
  ['INVALID_PERIOD', /^The start of the period/, () => 'La date de début doit précéder la date de fin.'],
  ['PERIOD_TOO_LONG', /^The (?:daily )?report covers at most (\d+) (days|months)/,
    (max, unit) => `Période trop longue : ${max} ${unit === 'days' ? 'jours' : 'mois'} au maximum.`,
    'Période trop longue pour ce rapport : réduisez-la.']
];

/** The French sentence of a rule; the one without details when the message did not give them all. */
function render([, , translate, plain]: Rule, match: RegExpExecArray): string {
  const groups = match.slice(1);
  return plain !== undefined && groups.some(group => group === undefined) ? plain : translate(...groups);
}

/** The code of a known English message (errors sent without a code), or null. */
export function codeFromMessage(message: string): ApiErrorCode | null {
  const text = message.trim();
  return RULES.find(([, pattern]) => pattern.test(text))?.[0] ?? null;
}

/** The French version of an API message alone, or null when the message is unknown. */
export function translateApiMessage(message: string): string | null {
  const text = message.trim();
  for (const rule of RULES) {
    const match = rule[1].exec(text);
    if (match) {
      return render(rule, match);
    }
  }
  return null;
}

/**
 * The French version of an API error: the code chooses the sentence, the message gives its details.
 * Null when neither is known (the caller then falls back on a generic message).
 */
export function translateApiError(code: string | null | undefined, message: string): string | null {
  const rules = RULES.filter(([ruleCode]) => ruleCode === code);
  if (rules.length === 0) {
    return translateApiMessage(message);
  }
  const text = message.trim();
  for (const rule of rules) {
    const match = rule[1].exec(text);
    if (match) {
      return render(rule, match);
    }
  }
  const [, , translate, plain] = rules[0];
  return plain ?? translate();
}
