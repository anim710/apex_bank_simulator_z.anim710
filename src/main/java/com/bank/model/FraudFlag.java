package com.bank.model;

import java.time.LocalDateTime;

/** A warning about suspicious activity on an account, for an admin to look at. */
public record FraudFlag(long id, String accountNumber, String reason, LocalDateTime createdAt) {
}
