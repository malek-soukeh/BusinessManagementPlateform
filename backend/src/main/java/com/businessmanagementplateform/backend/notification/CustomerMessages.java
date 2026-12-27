package com.businessmanagementplateform.backend.notification;

import com.businessmanagementplateform.backend.document.CompanyProperties;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.enums.DeliveryFailureReason;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** The French texts sent to a customer about his delivery. */
public final class CustomerMessages {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm");

    private CustomerMessages() {
    }

    /** Subject and body of an e-mail. */
    public record Message(String subject, String text) {
    }

    /** 1234.5 gives "1 234,500 DT". */
    static String dinars(BigDecimal amount) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.FRANCE);
        symbols.setGroupingSeparator(' ');
        symbols.setDecimalSeparator(',');
        return new DecimalFormat("#,##0.000", symbols).format(amount.setScale(3, RoundingMode.HALF_UP)) + " DT";
    }

    /** The invoice of a delivered order, paid at the delivery. */
    public static Message invoice(Invoice invoice, CompanyProperties company) {
        Order order = invoice.getOrder();
        String body = "Votre commande " + order.getOrderNumber() + " vous a été livrée. Vous trouverez en pièce jointe "
                + "la facture " + invoice.getInvoiceNumber() + " d'un montant de " + dinars(invoice.getNetTotal())
                + ", réglée à la livraison.\n\nMerci pour votre confiance.";
        return new Message("Facture " + invoice.getInvoiceNumber() + " de votre commande " + order.getOrderNumber(),
                letter(order.getCustomer(), body, company));
    }

    /**
     * The goods could not be delivered.
     *
     * @param cancelAt when the order is cancelled without news from the customer; null when it is not
     */
    public static Message failedDelivery(Order order, DeliveryFailureReason reason, Instant cancelAt, ZoneId zone,
                                         CompanyProperties company) {
        String body = "Nous n'avons pas pu vous livrer la commande " + order.getOrderNumber() + " : " + reason(reason) + ".\n\n"
                + (cancelAt == null
                        ? "Contactez-nous pour convenir d'une nouvelle livraison."
                        : "Sans nouvelle de votre part, elle sera annulée le " + DATE_TIME.format(cancelAt.atZone(zone))
                                + ". Contactez-nous avant pour convenir d'une nouvelle livraison.");
        return new Message("Livraison impossible : commande " + order.getOrderNumber(),
                letter(order.getCustomer(), body, company));
    }

    static String reason(DeliveryFailureReason reason) {
        return switch (reason) {
            case CUSTOMER_ABSENT -> "personne n'était présent pour la recevoir";
            case REFUSED -> "la marchandise a été refusée";
            case WRONG_ADDRESS -> "l'adresse de livraison est introuvable";
            case OTHER -> "un empêchement de notre livreur";
        };
    }

    private static String letter(Customer customer, String body, CompanyProperties company) {
        StringBuilder text = new StringBuilder()
                .append("Bonjour ").append(customer.getFirstName()).append(' ').append(customer.getLastName()).append(",\n\n")
                .append(body).append("\n\nCordialement,\n")
                .append(blank(company.name()) ? "Le service client" : company.name());
        if (!blank(company.phone())) {
            text.append("\nTél. : ").append(company.phone());
        }
        if (!blank(company.email())) {
            text.append('\n').append(company.email());
        }
        return text.toString();
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
