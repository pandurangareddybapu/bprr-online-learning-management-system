package com.bprr.lms.payment.internal.gateway;

import org.springframework.core.env.Environment;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.util.Arrays;

@Configuration(proxyBeanMethods = false)
class GatewayConfig {
    @Bean
    PaymentGateway paymentGateway(Environment env, RestClient.Builder rest, ObjectMapper json) {
        String provider = env.getProperty("lms.payments.provider", "sandbox");
        return switch (provider) {
            case "razorpay" -> new RazorpayGateway(rest, env.getProperty("lms.payments.razorpay.base-url", "https://api.razorpay.com"),
                    env.getProperty("lms.payments.razorpay.key-id"), env.getProperty("lms.payments.razorpay.key-secret"),
                    env.getProperty("lms.payments.razorpay.webhook-secret"), json);
            case "sandbox" -> {
                if (Arrays.asList(env.getActiveProfiles()).contains("prod"))
                    throw new IllegalStateException("The sandbox payment provider must not be used with the prod profile");
                yield new SandboxGateway(env.getProperty("lms.payments.sandbox.webhook-secret", "sandbox-webhook-secret"), json);
            }
            default -> throw new IllegalStateException("Unknown lms.payments.provider " + provider);
        };
    }
}
