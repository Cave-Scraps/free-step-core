package com.cavescrapes.fscore.customer;

import java.util.Objects;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.cavescrapes.fscore.bff.BastionAuthClient;

@Service
public class CustomerService {

    private final BastionAuthClient bastionAuthClient;

    public CustomerService(BastionAuthClient bastionAuthClient) {
        this.bastionAuthClient = Objects.requireNonNull(
                bastionAuthClient, "bastionAuthClient must not be null");
    }

    public BastionAuthClient.RegistrationResponse register(
            String email,
            String password,
            String displayName
    ) {
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email and password are required");
        }
        return bastionAuthClient.registerUser(email.trim(), password, displayName);
    }

    public BastionAuthClient.UserClaims currentUser(String accessToken) {
        BastionAuthClient.UserClaims claims = bastionAuthClient.currentUser(accessToken);
        parseSubject(claims.subjectId());
        return claims;
    }

    public BastionAuthClient.UserProfile profile(String accessToken) {
        BastionAuthClient.UserProfile profile = bastionAuthClient.profile(accessToken);
        parseSubject(profile.subjectId());
        return profile;
    }

    public CustomerContact contact(UUID customerId) {
        BastionAuthClient.UserContact contact = bastionAuthClient.customerContact(customerId);
        return new CustomerContact(contact.displayName(), contact.phoneNumber());
    }

    public BastionAuthClient.UserProfile updateProfile(
            String accessToken,
            String displayName,
            String phoneNumber
    ) {
        if (displayName == null && phoneNumber == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "At least one profile field is required");
        }
        String customerSubjectId = currentUser(accessToken).subjectId();
        BastionAuthClient.UserProfile profile = bastionAuthClient.updateProfile(
                accessToken, displayName, phoneNumber);
        if (!customerSubjectId.equals(profile.subjectId())) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Bastion returned a different profile subject");
        }
        return profile;
    }

    public UUID customerId(String accessToken) {
        return parseSubject(currentUser(accessToken).subjectId());
    }

    private UUID parseSubject(String subjectId) {
        try {
            if (subjectId == null) {
                throw new IllegalArgumentException("subjectId must not be null");
            }
            return UUID.fromString(subjectId);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid customer subject", ex);
        }
    }

    public record CustomerContact(String displayName, String phoneNumber) {
    }
}
