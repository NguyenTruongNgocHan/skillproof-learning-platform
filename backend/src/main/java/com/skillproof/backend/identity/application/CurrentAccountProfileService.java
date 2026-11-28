package com.skillproof.backend.identity.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.infrastructure.CurrentAccountProfileJdbcRepository;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CurrentAccountProfileService {
  private final CurrentAccountProfileJdbcRepository repository;
  public CurrentAccountProfileService(CurrentAccountProfileJdbcRepository repository) { this.repository = repository; }

  public Map<String, Object> get(AuthenticatedActor actor) { return repository.find(actor.userId()); }

  @Transactional
  public Map<String, Object> update(AuthenticatedActor actor, Map<String, Object> body) {
    String displayName = RequestValues.requiredText(body, "displayName", 100);
    if (displayName.length() < 2) throw BusinessException.badRequest("INVALID_DISPLAY_NAME", "Display name must contain at least two characters");
    String locale = RequestValues.requiredText(body, "locale", 16);
    Locale parsedLocale = Locale.forLanguageTag(locale);
    if (parsedLocale.getLanguage().isBlank() || !parsedLocale.toLanguageTag().equalsIgnoreCase(locale)) {
      throw BusinessException.badRequest("INVALID_LOCALE", "Locale must be a valid BCP 47 language tag");
    }
    String timezone = RequestValues.requiredText(body, "timezone", 64);
    try { ZoneId.of(timezone); }
    catch (DateTimeException ex) { throw BusinessException.badRequest("INVALID_TIMEZONE", "Timezone must be a valid IANA zone ID"); }
    if (repository.update(actor.userId(), displayName, locale, timezone) != 1) {
      throw BusinessException.conflict("ACCOUNT_NOT_EDITABLE", "Only active accounts can update profile settings");
    }
    return repository.find(actor.userId());
  }
}
