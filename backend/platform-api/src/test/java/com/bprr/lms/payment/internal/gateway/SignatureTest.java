package com.bprr.lms.payment.internal.gateway;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class SignatureTest {
    @Test
    void razorpayStyleCheckoutSignature() {
        // HMAC_SHA256("order_1|pay_1", "secret")
        String expected = Hmac.sha256Hex("secret", "order_1|pay_1");
        var sandbox = new SandboxGateway("secret", JsonMapper.builder().build());
        assertThat(sandbox.verifyPaymentSignature("order_1", "pay_1", expected)).isTrue();
        assertThat(sandbox.verifyPaymentSignature("order_1", "pay_2", expected)).isFalse();
        assertThat(sandbox.verifyWebhookSignature("{}", Hmac.sha256Hex("secret", "{}"))).isTrue();
        assertThat(sandbox.verifyWebhookSignature("{}", null)).isFalse();
    }
}
