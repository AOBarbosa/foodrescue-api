package br.com.seudominio.perishrescue.rest.boot;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Settings of the framework's web layer, bound from {@code perishrescue.api.*}
 * and {@code perishrescue.security.*}. The kernel's business settings live in
 * {@code PerishRescueProperties}.
 *
 * <p>The JWT secret has no default: an instance that does not set
 * {@code perishrescue.security.jwt.secret} fails at startup instead of
 * signing tokens with a known key.</p>
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@Validated
@ConfigurationProperties(prefix = "perishrescue")
public class PerishRescueWebProperties {

    private final Api api = new Api();

    @Valid
    private final Security security = new Security();

    public Api getApi() {
        return api;
    }

    public Security getSecurity() {
        return security;
    }

    /**
     * Swagger UI.
     */
    public static class Api {

        /** Title shown in the Swagger UI. */
        private String title = "PerishRescue API";

        /** Description shown in the Swagger UI. */
        private String description = "REST API for rescuing perishable resources: "
                + "offerers publish surplus that beneficiaries reserve and pick up.";

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public String getDescription() {
            return description;
        }

        public void setDescription(String description) {
            this.description = description;
        }
    }

    /**
     * Authentication.
     */
    public static class Security {

        @Valid
        private final Jwt jwt = new Jwt();

        public Jwt getJwt() {
            return jwt;
        }

        /**
         * JWT issuing and checking.
         */
        public static class Jwt {

            /** HMAC signing secret, at least 32 bytes for HS256. */
            @NotBlank
            private String secret;

            /** How long, in milliseconds, an issued token stays valid. */
            @Positive
            private long expirationMs = 3_600_000;

            public String getSecret() {
                return secret;
            }

            public void setSecret(String secret) {
                this.secret = secret;
            }

            public long getExpirationMs() {
                return expirationMs;
            }

            public void setExpirationMs(long expirationMs) {
                this.expirationMs = expirationMs;
            }
        }
    }
}
