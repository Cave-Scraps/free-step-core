package com.cavescraps.fscore.bff;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import org.junit.jupiter.api.Test;

class BastionOAuthClientTest {

    @Test
    void buildsPkceAuthorizationUrlWithoutClientSecret() {
        BastionOAuthClient client = new BastionOAuthClient(
                "https://bastion.example/oauth2/authorize",
                "https://bastion.example/oauth2/token",
                "freestep-core",
                "client-secret",
                "https://core.example/api/customer/callback"
        );
        String verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk";

        assertEquals(
                "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
                BastionOAuthClient.codeChallenge(verifier)
        );
        URI authorizationUri = client.buildAuthorizationUri("state-value", BastionOAuthClient.codeChallenge(verifier));
        String uriText = authorizationUri.toString();
        assertTrue(uriText.contains("response_type=code"));
        assertTrue(uriText.contains("code_challenge_method=S256"));
        assertTrue(uriText.contains("state=state-value"));
        assertFalse(uriText.contains("client-secret"));
    }
}
