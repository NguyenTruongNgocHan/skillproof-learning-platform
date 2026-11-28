package com.skillproof.backend.organization.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.organization.domain.OrganizationAuthority;
import com.skillproof.backend.organization.infrastructure.OrganizationJdbcRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Organization profile and revision lifecycle use cases. */
@Service
public class OrganizationProfileService {
  private final OrganizationJdbcRepository repository;
  private final PermissionService permissions;

  public OrganizationProfileService(OrganizationJdbcRepository repository, PermissionService permissions) {
    this.repository = repository;
    this.permissions = permissions;
  }

  @Transactional
  public UUID create(AuthenticatedActor actor, Map<String, Object> body) {
    if (actor.role() != UserRole.ORGANIZER) {
      throw BusinessException.forbidden("ORGANIZER_REQUIRED", "Only organizer accounts may create an organization");
    }
    return repository.create(actor.userId(), profile(body));
  }

  public List<Map<String, Object>> mine(AuthenticatedActor actor) {
    return repository.mine(actor.userId());
  }

  public Map<String, Object> get(AuthenticatedActor actor, UUID organizationId) {
    permissions.requireOrganizationAuthority(actor, organizationId, OrganizationAuthority.MANAGE_PROFILE);
    return repository.organization(organizationId);
  }

  public List<Map<String,Object>> revisions(AuthenticatedActor actor, UUID organizationId) {
    permissions.requireOrganizationAuthority(actor, organizationId, OrganizationAuthority.MANAGE_PROFILE);
    return repository.revisions(organizationId);
  }

  @Transactional
  public UUID saveRevision(AuthenticatedActor actor, UUID organizationId, Map<String, Object> body) {
    permissions.requireOrganizationAuthority(actor, organizationId, OrganizationAuthority.MANAGE_PROFILE);
    Map<String, Object> current = repository.organization(organizationId);
    if ("PENDING".equals(current.get("status"))) {
      throw BusinessException.conflict("ORGANIZATION_REVIEW_PENDING", "A pending organization revision cannot be edited");
    }
    Map<String, Object> values = profile(body);
    UUID currentRevisionId = (UUID) current.get("current_revision_id");
    if ("DRAFT".equals(current.get("revision_status"))) {
      if (repository.updateDraft(currentRevisionId, values) != 1) {
        throw BusinessException.conflict("REVISION_NOT_EDITABLE", "Only a draft revision can be edited");
      }
      return currentRevisionId;
    }
    UUID nextRevisionId = repository.insertRevision(organizationId,
        repository.nextRevisionNumber(organizationId), values);
    repository.pointToRevision(organizationId, nextRevisionId);
    return nextRevisionId;
  }

  @Transactional
  public void submitRevision(AuthenticatedActor actor, UUID organizationId) {
    permissions.requireOrganizationAuthority(actor, organizationId, OrganizationAuthority.MANAGE_PROFILE);
    Map<String, Object> current = repository.organization(organizationId);
    UUID revisionId = (UUID) current.get("current_revision_id");
    if (repository.distinctCompanyImageCount(revisionId) < 3) {
      throw BusinessException.conflict("ORGANIZATION_EVIDENCE_INCOMPLETE", "Attach at least three distinct, available company evidence images before submitting the revision");
    }
    if (repository.submit(organizationId, revisionId) != 1) {
      throw BusinessException.conflict("REVISION_NOT_SUBMITTABLE", "The current organization revision is not a draft");
    }
  }

  private Map<String, Object> profile(Map<String, Object> body) {
    String countryCode = RequestValues.optionalText(body, "countryCode", 2);
    if (countryCode != null && !countryCode.matches("[A-Za-z]{2}")) {
      throw BusinessException.badRequest("INVALID_COUNTRY_CODE", "countryCode must contain two letters");
    }
    Map<String, Object> values = new HashMap<>();
    values.put("legalName", RequestValues.requiredText(body, "legalName", 200));
    values.put("displayName", RequestValues.requiredText(body, "displayName", 160));
    values.put("websiteUrl", RequestValues.optionalText(body, "websiteUrl", 500));
    values.put("industry", RequestValues.optionalText(body, "industry", 120));
    values.put("countryCode", countryCode == null ? null : countryCode.toUpperCase(Locale.ROOT));
    values.put("registrationNumber", RequestValues.optionalText(body, "registrationNumber", 100));
    values.put("contactName", RequestValues.optionalText(body, "contactName", 160));
    values.put("contactEmail", RequestValues.optionalText(body, "contactEmail", 320));
    values.put("contactPhone", RequestValues.optionalText(body, "contactPhone", 40));
    return values;
  }
}
