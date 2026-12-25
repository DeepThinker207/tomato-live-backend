package com.deepesh.tomatolive.payment.service;

import com.deepesh.tomatolive.common.exception.ApiException;
import com.deepesh.tomatolive.common.exception.ErrorCode;
import com.deepesh.tomatolive.payment.config.PaymentWebhookProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

@Component
public class PaymentWebhookSignatureVerifier {

    private static final String HMAC_SHA256 = "HmacSHA256";

    private final PaymentWebhookProperties properties;

    public PaymentWebhookSignatureVerifier(PaymentWebhookProperties properties) {
        this.properties = properties;
    }

    public void verify(String signatureHeader, byte[] rawBody) {
        String secret = properties.secret();
        if (secret == null || secret.isBlank()) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR);
        }
        ParsedSignature parsed = parse(signatureHeader);
        long now = Instant.now().getEpochSecond();
        long tolerance = properties.toleranceSeconds();
        if (tolerance < 0 || parsed.timestamp() < 0 || Math.abs(now - parsed.timestamp()) > tolerance) {
            throw new ApiException(ErrorCode.PAYMENT_WEBHOOK_TIMESTAMP_INVALID);
        }

        byte[] expected = hmacSha256(secret, parsed.timestamp(), rawBody);
        byte[] provided;
        try {
            provided = HexFormat.of().parseHex(parsed.signature());
        } catch (IllegalArgumentException ex) {
            throw new ApiException(ErrorCode.PAYMENT_WEBHOOK_SIGNATURE_INVALID);
        }
        if (!MessageDigest.isEqual(expected, provided)) {
            throw new ApiException(ErrorCode.PAYMENT_WEBHOOK_SIGNATURE_INVALID);
        }
    }

    private ParsedSignature parse(String header) {
        if (header == null || header.isBlank()) {
            throw new ApiException(ErrorCode.PAYMENT_WEBHOOK_SIGNATURE_INVALID);
        }
        String timestamp = null;
        String signature = null;
        for (String part : header.split(",")) {
            String trimmed = part.trim();
            int eq = trimmed.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String key = trimmed.substring(0, eq).trim();
            String value = trimmed.substring(eq + 1).trim();
            if ("t".equals(key)) {
                timestamp = value;
            } else if ("v1".equals(key)) {
                signature = value;
            }
        }
        if (timestamp == null || signature == null || signature.isBlank()) {
            throw new ApiException(ErrorCode.PAYMENT_WEBHOOK_SIGNATURE_INVALID);
        }
        try {
            return new ParsedSignature(Long.parseLong(timestamp), signature);
        } catch (NumberFormatException ex) {
            throw new ApiException(ErrorCode.PAYMENT_WEBHOOK_TIMESTAMP_INVALID);
        }
    }

    private byte[] hmacSha256(String secret, long timestamp, byte[] rawBody) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            mac.update((timestamp + ".").getBytes(StandardCharsets.US_ASCII));
            return mac.doFinal(rawBody);
        } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
            throw new IllegalStateException("Unable to compute webhook signature", ex);
        }
    }

    private record ParsedSignature(long timestamp, String signature) {
    }
}
