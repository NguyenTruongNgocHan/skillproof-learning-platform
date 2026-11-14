package com.skillproof.backend.access.application;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.skillproof.backend.access.contract.AccessPolicyQuery;
import com.skillproof.backend.commerce.contract.ProductOfferQuery;
import com.skillproof.backend.commerce.domain.ProductType;
import static com.skillproof.backend.common.feature.FeatureSupport.allow;
import static com.skillproof.backend.common.feature.FeatureSupport.check;
import static com.skillproof.backend.common.feature.FeatureSupport.hash;
import static com.skillproof.backend.common.feature.FeatureSupport.id;
import static com.skillproof.backend.common.feature.FeatureSupport.text;
import static com.skillproof.backend.common.feature.FeatureSupport.token;
import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import com.skillproof.backend.identity.contract.InvitedLearnerActivation;
import com.skillproof.backend.organization.contract.ScopedAuthorityQuery;

@Service
public class AccessWorkflowService implements AccessPolicyQuery {
  private final JdbcTemplate db;
  private final IdentityAccessQuery users;
  private final InvitedLearnerActivation activation;
  private final ScopedAuthorityQuery rights;
  private final ProductOfferQuery products;
  private final AccessGrantService grants;
  private final JavaMailSender mail;
  private final String frontend;

  public AccessWorkflowService(
      JdbcTemplate d,
      IdentityAccessQuery u,
      InvitedLearnerActivation a,
      ScopedAuthorityQuery r,
      ProductOfferQuery p,
      AccessGrantService g,
      JavaMailSender m,
      @Value("${skillproof.organization.frontend-url:http://localhost:5173}") String f) {
    db = d;
    users = u;
    activation = a;
    rights = r;
    products = p;
    grants = g;
    mail = m;
    frontend = f;
  }

  public String mode(String type, UUID product) {
    var r =
        db.queryForList(
            "select mode from access_policy_v2 where product_type=? and product_id=?",
            type,
            product);
    return r.isEmpty() ? null : (String) r.getFirst().get("mode");
  }

  private UUID organization(ProductType type, UUID product) {
    var offer = products.offer(type, product);
    check(offer.organizationId() != null, "ORGANIZATION_PRODUCT_REQUIRED");
    return offer.organizationId();
  }

  private void manage(UUID actor, UUID org, ProductType type, UUID product) {
    var offer = products.offer(type, product);
    check(org.equals(offer.organizationId()), "PRODUCT_ORG_MISMATCH");
    String scope = type == ProductType.RESOURCE ? "LIBRARY" : "COURSE";
    UUID root =
        type == ProductType.RESOURCE
            ? product
            : db.queryForObject(
                "select course_id from course_version where id=?", UUID.class, product);
    rights.require(actor, org, "ACCESS_MANAGE", scope, root);
  }

  @Transactional
  public void policy(UUID actor, ProductType type, UUID product, String mode) {
    UUID org = organization(type, product);
    manage(actor, org, type, product);
    check(
        Set.of("PUBLIC_FREE", "PAID", "INVITE_ONLY", "APPLICATION_REQUIRED").contains(mode),
        "ACCESS_MODE");
    long price = products.offer(type, product).priceVnd();
    check(!"PUBLIC_FREE".equals(mode) || price == 0, "FREE_PRICE_MISMATCH");
    check(!"PAID".equals(mode) || price >= 5000, "PAID_PRICE_MISMATCH");
    check(
        !"APPLICATION_REQUIRED".equals(mode) || price == 0,
        "APPLICATION_ACCESS_MUST_BE_FREE_AFTER_APPROVAL");
    db.update(
        "insert into access_policy_v2 values(?,?,?,?) on conflict(product_type,product_id) do"
            + " update set mode=excluded.mode,updated_by=excluded.updated_by",
        type.name(),
        product,
        mode,
        actor);
  }

  public Map<String, Object> readPolicy(UUID actor, ProductType type, UUID product) {
    UUID org = organization(type, product);
    manage(actor, org, type, product);
    String mode = mode(type.name(), product);
    var offer = products.offer(type, product);
    return Map.of(
        "type",
        type,
        "productId",
        product,
        "mode",
        mode == null ? "LEGACY" : mode,
        "priceVnd",
        offer.priceVnd());
  }

  @Transactional
  public UUID invite(UUID actor, UUID org, String email, ProductType type, UUID product) {
    manage(actor, org, type, product);
    String address = text(email, 320).toLowerCase(Locale.ROOT);
    check(address.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"), "EMAIL_INVALID");
    String raw = token();
    UUID id = UUID.randomUUID();
    db.update(
        "insert into"
            + " learner_access_invitation(id,organization_id,email,product_type,product_id,token_hash,invited_by,expires_at)"
            + " values(?,?,?,?,?,?,?,now()+interval '7 days')",
        id,
        org,
        address,
        type.name(),
        product,
        hash(raw),
        actor);
    TransactionSynchronizationManager.registerSynchronization(
    new TransactionSynchronization() {
      @Override
      public void afterCommit() {
        SimpleMailMessage m = new SimpleMailMessage();
        m.setTo(address);
        m.setSubject("SkillProof access invitation");
        m.setText(frontend + "/activate-access?token=" + raw);
        mail.send(m);
      }
    });
    return id;
  }

  private Map<String, Object> invitation(String raw) {
    return db.queryForMap(
        "select *,expires_at>now() timely from learner_access_invitation where token_hash=? for"
            + " update",
        hash(text(raw, 200)));
  }

  @Transactional
  public void accept(UUID actor, String raw) {
    var i = invitation(raw);
    allow(
        users.isActiveLearner(actor)
            && users.find(actor).orElseThrow().email().equalsIgnoreCase((String) i.get("email")));
    acceptLocked(actor, i);
  }

  private void acceptLocked(UUID learner, Map<String, Object> i) {
    if ("ACCEPTED".equals(i.get("status"))) {
      allow(learner.equals(i.get("accepted_by")));
      return;
    }
    check(
        "PENDING".equals(i.get("status")) && Boolean.TRUE.equals(i.get("timely")),
        "INVITATION_EXPIRED");
    grants.grantOrganization(
        id(i, "invited_by"),
        id(i, "organization_id"),
        learner,
        ProductType.valueOf((String) i.get("product_type")),
        id(i, "product_id"),
        null);
    db.update(
        "update learner_access_invitation set status='ACCEPTED',accepted_by=? where id=?",
        learner,
        i.get("id"));
  }

  @Transactional
  public UUID activate(String raw, String name, String password) {
    var i = invitation(raw);
    check(
        "PENDING".equals(i.get("status")) && Boolean.TRUE.equals(i.get("timely")),
        "INVITATION_EXPIRED");
    UUID learner = activation.createVerified((String) i.get("email"), name, password);
    acceptLocked(learner, i);
    return learner;
  }

  @Transactional
  public UUID apply(UUID learner, ProductType type, UUID product, String note) {
    allow(users.isActiveLearner(learner));
    users.lockActiveAccount(learner);
    check("APPLICATION_REQUIRED".equals(mode(type.name(), product)), "APPLICATION_NOT_ALLOWED");
    UUID org = organization(type, product);
    var old =
        db.queryForList(
            "select id from access_request where learner_id=? and product_type=? and product_id=?"
                + " and status='PENDING'",
            learner,
            type.name(),
            product);
    if (!old.isEmpty()) return id(old.getFirst(), "id");
    UUID id = UUID.randomUUID();
    db.update(
        "insert into access_request(id,organization_id,learner_id,product_type,product_id,note)"
            + " values(?,?,?,?,?,?)",
        id,
        org,
        learner,
        type.name(),
        product,
        text(note, 1000));
    return id;
  }

  @Transactional
  public void decide(UUID actor, UUID request, boolean approve, String reason) {
    var r = db.queryForMap("select * from access_request where id=? for update", request);
    ProductType type = ProductType.valueOf((String) r.get("product_type"));
    manage(actor, id(r, "organization_id"), type, id(r, "product_id"));
    text(reason, 1000);
    check("PENDING".equals(r.get("status")), "REQUEST_DECIDED");
    if (approve)
      grants.grantOrganization(
          actor, id(r, "organization_id"), id(r, "learner_id"), type, id(r, "product_id"), null);
    db.update(
        "update access_request set status=?,note=?,decided_by=?,decided_at=now() where id=?",
        approve ? "APPROVED" : "REJECTED",
        reason,
        actor,
        request);
  }

  public List<Map<String, Object>> requests(UUID actor, UUID org) {
    rights.require(actor, org, "ACCESS_MANAGE", "ORGANIZATION", null);
    return db.queryForList(
        "select * from access_request where organization_id=? order by created_at desc limit 100",
        org);
  }

  @Transactional
  public void revokeInvitation(UUID actor, UUID id) {
    var i = db.queryForMap("select * from learner_access_invitation where id=? for update", id);
    manage(
        actor,
        id(i, "organization_id"),
        ProductType.valueOf((String) i.get("product_type")),
        id(i, "product_id"));
    check("PENDING".equals(i.get("status")), "INVITATION_CLOSED");
    db.update("update learner_access_invitation set status='REVOKED' where id=?", id);
  }
}
