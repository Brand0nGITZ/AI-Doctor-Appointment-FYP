package com.careLink.backend.service;

import com.careLink.backend.entity.Invoice;
import com.careLink.backend.exception.ApiException;
import com.stripe.StripeClient;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.net.Webhook;
import com.stripe.param.checkout.SessionCreateParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Thin wrapper around the Stripe SDK so payment logic can be tested without calling Stripe. */
@Component
public class StripeCheckoutGateway {
    private static final Logger log = LoggerFactory.getLogger(StripeCheckoutGateway.class);
    private static final long SIGNATURE_TOLERANCE_SECONDS = 300;

    public record CheckoutSession(String id, String url) {}

    private final String secretKey;
    private final String webhookSecret;

    public StripeCheckoutGateway(@Value("${carelink.stripe.secret-key:}") String secretKey,
                                 @Value("${carelink.stripe.webhook-secret:}") String webhookSecret) {
        this.secretKey = secretKey;
        this.webhookSecret = webhookSecret;
    }

    public CheckoutSession createCheckout(Invoice invoice, String successUrl, String cancelUrl) {
        if (secretKey == null || secretKey.isBlank())
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Online payment is not configured. Please pay at the clinic counter.");
        SessionCreateParams params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .addAllowedPaymentMethodType(SessionCreateParams.AllowedPaymentMethodType.CARD)
                .addAllowedPaymentMethodType(SessionCreateParams.AllowedPaymentMethodType.FPX)
                .setSuccessUrl(successUrl)
                .setCancelUrl(cancelUrl)
                .setClientReferenceId(invoice.getId().toString())
                .putMetadata("invoiceId", invoice.getId().toString())
                .addLineItem(SessionCreateParams.LineItem.builder()
                        .setQuantity(1L)
                        .setPriceData(SessionCreateParams.LineItem.PriceData.builder()
                                .setCurrency(invoice.getCurrency().toLowerCase())
                                .setUnitAmount(invoice.amountInSen())
                                .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                        .setName(invoice.getClinic().getName() + " - " + invoice.getInvoiceNumber())
                                        .build())
                                .build())
                        .build())
                .build();
        try {
            Session session = new StripeClient(secretKey).v1().checkout().sessions().create(params);
            return new CheckoutSession(session.getId(), session.getUrl());
        } catch (StripeException exception) {
            log.warn("Stripe checkout creation failed for invoice {}: {}", invoice.getId(), exception.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Could not start the online payment. Please try again.");
        }
    }

    /** Throws 400 unless the payload was signed by Stripe with our webhook secret. */
    public void verifySignature(String payload, String signatureHeader) {
        if (webhookSecret == null || webhookSecret.isBlank())
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Stripe webhook secret is not configured.");
        if (signatureHeader == null || signatureHeader.isBlank())
            throw new ApiException(HttpStatus.BAD_REQUEST, "Missing Stripe signature.");
        try {
            Webhook.Signature.verifyHeader(payload, signatureHeader, webhookSecret, SIGNATURE_TOLERANCE_SECONDS);
        } catch (SignatureVerificationException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid Stripe signature.");
        }
    }
}
