package com.smartcampus.smart_campus.security;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;

@Configuration(proxyBeanMethods = false)
@Profile("!test")
public class JwtKeyConfiguration {

    @Bean
    JwtKeyPair jwtKeyPair(JwtProperties properties) {
        Path privatePath = requiredPath(properties.getPrivateKeyPath(), "JWT_PRIVATE_KEY_PATH");
        Path publicPath = requiredPath(properties.getPublicKeyPath(), "JWT_PUBLIC_KEY_PATH");

        try {
            PrivateKey privateKey = KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(readPem(privatePath, "PRIVATE KEY")));
            RSAPublicKey publicKey = (RSAPublicKey) KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(readPem(publicPath, "PUBLIC KEY")));
            if (publicKey.getModulus().bitLength() < 2048) {
                throw new IllegalStateException("The JWT RSA key must be at least 2048 bits.");
            }
            verifyKeyPair(privateKey, publicKey);
            return new JwtKeyPair(privateKey, publicKey);
        } catch (IOException | java.security.GeneralSecurityException exception) {
            throw new IllegalStateException(
                    "Unable to load or validate JWT key files configured by "
                            + "JWT_PRIVATE_KEY_PATH and JWT_PUBLIC_KEY_PATH.",
                    exception);
        }
    }

    @Bean
    JwtEncoder jwtEncoder(JwtKeyPair keyPair, JwtProperties properties) {
        RSAKey rsaKey = new RSAKey.Builder(keyPair.publicKey())
                .privateKey(keyPair.privateKey())
                .keyID(properties.getKeyId())
                .build();
        JWKSource<SecurityContext> jwkSource =
                new ImmutableJWKSet<>(new JWKSet(rsaKey));
        return new NimbusJwtEncoder(jwkSource);
    }

    @Bean
    JwtDecoder jwtDecoder(JwtKeyPair keyPair, JwtProperties properties) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(keyPair.publicKey())
                .signatureAlgorithm(SignatureAlgorithm.RS256)
                .build();
        OAuth2TokenValidator<Jwt> audienceValidator = jwt ->
                jwt.getAudience() != null
                        && jwt.getAudience().contains(properties.getAudience())
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(
                                new OAuth2Error("invalid_token", "Invalid token audience.", null));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtIssuerValidator(properties.getIssuer()),
                new JwtTimestampValidator(),
                audienceValidator));
        return decoder;
    }

    private Path requiredPath(String configuredPath, String environmentVariable) {
        if (configuredPath == null || configuredPath.isBlank()) {
            throw new IllegalStateException(
                    "JWT signing configuration is missing. Set " + environmentVariable
                            + " to a readable PEM file path.");
        }
        Path path = Path.of(configuredPath);
        if (!Files.isRegularFile(path) || !Files.isReadable(path)) {
            throw new IllegalStateException(
                    environmentVariable + " must point to a readable PEM file.");
        }
        return path;
    }

    private byte[] readPem(Path path, String keyType) throws IOException {
        String pem = Files.readString(path);
        String begin = "-----BEGIN " + keyType + "-----";
        String end = "-----END " + keyType + "-----";
        if (!pem.contains(begin) || !pem.contains(end)) {
            throw new IllegalStateException(
                    "The JWT key file must contain a PEM-encoded " + keyType + ".");
        }
        String encoded = pem.replace(begin, "")
                .replace(end, "")
                .replaceAll("\\s", "");
        return Base64.getDecoder().decode(encoded);
    }

    private void verifyKeyPair(PrivateKey privateKey, RSAPublicKey publicKey)
            throws java.security.GeneralSecurityException {
        byte[] challenge = "smart-campus-jwt-key-check"
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(privateKey);
        signer.update(challenge);
        byte[] signature = signer.sign();

        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(publicKey);
        verifier.update(challenge);
        if (!verifier.verify(signature)) {
            throw new IllegalStateException("The configured JWT RSA key pair does not match.");
        }
    }

    record JwtKeyPair(PrivateKey privateKey, RSAPublicKey publicKey) {
    }
}
