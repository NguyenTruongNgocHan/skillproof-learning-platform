package com.skillproof.backend.identity.application;
import com.skillproof.backend.identity.domain.AuthenticatedActor; import java.time.Instant;
public interface AccessTokenIssuer { IssuedAccessToken issue(AuthenticatedActor actor); record IssuedAccessToken(String token,Instant expiresAt){} }
