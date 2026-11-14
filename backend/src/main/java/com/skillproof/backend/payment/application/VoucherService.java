package com.skillproof.backend.payment.application;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.commerce.contract.ProductOfferQuery;
import com.skillproof.backend.commerce.domain.ProductType;
import com.skillproof.backend.course.contract.CourseWorkspaceQuery;
import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import com.skillproof.backend.operations.contract.ActivityJournal;
import com.skillproof.backend.organization.contract.ScopedAuthorityQuery;
import com.skillproof.backend.payment.domain.VoucherRules;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VoucherService {
  private final JdbcTemplate db;
  private final ProductOfferQuery offers;
  private final ScopedAuthorityQuery rights;
  private final IdentityAccessQuery users;
  private final CourseWorkspaceQuery courses;
  private final ActivityJournal audit;

  public VoucherService(
      JdbcTemplate d,
      ProductOfferQuery o,
      ScopedAuthorityQuery r,
      IdentityAccessQuery u,
      CourseWorkspaceQuery c,
      ActivityJournal a) {
    db = d;
    offers = o;
    rights = r;
    users = u;
    courses = c;
    audit = a;
  }

  public record Create(
      String code,
      ProductType productType,
      UUID productId,
      String kind,
      long value,
      Long maxDiscountVnd,
      long minimumPriceVnd,
      int maxUses,
      int perLearner,
      Instant startsAt,
      Instant endsAt) {}

  public record Quote(String code, long baseAmountVnd, long discountVnd, long amountVnd) {}

  public Map<String, Object> breakdown(UUID learner, UUID order) {
    allow(users.isActiveLearner(learner));
    var paid =
        db.queryForMap(
            "select amount_vnd,product_type,product_id from payment_order where id=? and"
                + " learner_id=?",
            order,
            learner);
    var redeemed =
        db.queryForList(
            "select code_snapshot,base_amount_vnd,discount_vnd,status from voucher_redemption where"
                + " order_id=?",
            order);
    return Map.of("orderId", order, "amountVnd", paid.get("amount_vnd"), "voucher", redeemed);
  }

  private String code(String value) {
    String c = text(value, 40).toUpperCase(Locale.ROOT);
    check(c.matches("[A-Z0-9][A-Z0-9_-]{3,39}"), "VOUCHER_CODE_INVALID");
    return c;
  }

  private UUID manage(UUID actor, ProductType type, UUID product) {
    allow(users.isActiveLearner(actor));
    check(type != ProductType.CERTIFICATION, "CERTIFICATION_BUNDLED");
    var offer = offers.offer(type, product);
    if (offer.organizationId() != null) {
      UUID resource = type == ProductType.COURSE ? courses.context(product).courseId() : product;
      rights.require(
          actor,
          offer.organizationId(),
          "PRICING_MANAGE",
          type == ProductType.COURSE ? "COURSE" : "LIBRARY",
          resource);
    } else {
      check(type == ProductType.COMMUNITY, "PRODUCT_HAS_NO_COMMERCIAL_OWNER");
      allow(
          db.queryForObject(
                  "select count(*) from community_revision r join community_content c on"
                      + " c.id=r.content_id where r.id=? and c.creator_id=? and"
                      + " c.status<>'REMOVED'",
                  Integer.class,
                  product,
                  actor)
              == 1);
    }
    return offer.organizationId();
  }

  @Transactional
  public UUID create(UUID actor, Create p) {
    check(p != null && p.productType() != null && p.productId() != null, "PRODUCT_REQUIRED");
    UUID org = manage(actor, p.productType(), p.productId());
    check(
        p.startsAt() != null
            && p.endsAt() != null
            && p.endsAt().isAfter(p.startsAt())
            && p.endsAt().isAfter(Instant.now()),
        "VOUCHER_WINDOW");
    check(
        p.maxUses() > 0
            && p.maxUses() <= 1000000
            && p.perLearner() > 0
            && p.perLearner() <= p.maxUses()
            && p.minimumPriceVnd() >= 0,
        "VOUCHER_LIMITS");
    VoucherRules.discount(1000000000L, p.kind(), p.value(), p.maxDiscountVnd());
    UUID id = UUID.randomUUID();
    db.update(
        "insert into"
            + " payment_voucher(id,code,organization_id,created_by,product_type,product_id,kind,value,max_discount_vnd,minimum_price_vnd,max_uses,per_learner,starts_at,ends_at)"
            + " values(?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
        id,
        code(p.code()),
        org,
        actor,
        p.productType().name(),
        p.productId(),
        p.kind(),
        p.value(),
        p.maxDiscountVnd(),
        p.minimumPriceVnd(),
        p.maxUses(),
        p.perLearner(),
        java.sql.Timestamp.from(p.startsAt()),
        java.sql.Timestamp.from(p.endsAt()));
    audit.record(actor, org, "VOUCHER_CREATED", id, "Exact product/version coupon; nonstackable");
    return id;
  }

  @Transactional
  public void active(UUID actor, UUID voucher, boolean active) {
    var v = db.queryForMap("select * from payment_voucher where id=? for update", voucher);
    manage(actor, ProductType.valueOf((String) v.get("product_type")), id(v, "product_id"));
    db.update("update payment_voucher set active=? where id=?", active, voucher);
    audit.record(
        actor,
        id(v, "organization_id"),
        "VOUCHER_VISIBILITY_CHANGED",
        voucher,
        Boolean.toString(active));
  }

  public List<Map<String, Object>> list(UUID actor, ProductType type, UUID product) {
    manage(actor, type, product);
    return db.queryForList(
        "select v.*,(select count(*) from voucher_redemption r where r.voucher_id=v.id and r.status"
            + " in('RESERVED','CONSUMED')) allocated_uses from payment_voucher v where"
            + " product_type=? and product_id=? order by created_at desc",
        type.name(),
        product);
  }

  private Map<String, Object> validate(
      UUID learner, ProductType type, UUID product, String value, long price, boolean lock) {
    var rows =
        db.queryForList(
            "select * from payment_voucher where code=?" + (lock ? " for update" : ""),
            code(value));
    check(rows.size() == 1, "VOUCHER_UNAVAILABLE");
    var v = rows.getFirst();
    Instant now = Instant.now();
    check(
        Boolean.TRUE.equals(v.get("active"))
            && ((java.sql.Timestamp) v.get("starts_at")).toInstant().compareTo(now) <= 0
            && ((java.sql.Timestamp) v.get("ends_at")).toInstant().isAfter(now),
        "VOUCHER_UNAVAILABLE");
    check(
        type.name().equals(v.get("product_type")) && product.equals(v.get("product_id")),
        "VOUCHER_PRODUCT_MISMATCH");
    check(price >= ((Number) v.get("minimum_price_vnd")).longValue(), "VOUCHER_MINIMUM_PRICE");
    check(
        db.queryForObject(
                "select count(*) from voucher_redemption where voucher_id=? and status"
                    + " in('RESERVED','CONSUMED')",
                Integer.class,
                v.get("id"))
            < ((Number) v.get("max_uses")).intValue(),
        "VOUCHER_EXHAUSTED");
    check(
        db.queryForObject(
                "select count(*) from voucher_redemption where voucher_id=? and learner_id=? and"
                    + " status in('RESERVED','CONSUMED')",
                Integer.class,
                v.get("id"),
                learner)
            < ((Number) v.get("per_learner")).intValue(),
        "VOUCHER_LEARNER_LIMIT");
    return v;
  }

  private Quote quote(Map<String, Object> v, long price) {
    long discount =
        VoucherRules.discount(
            price,
            (String) v.get("kind"),
            ((Number) v.get("value")).longValue(),
            v.get("max_discount_vnd") == null
                ? null
                : ((Number) v.get("max_discount_vnd")).longValue());
    check(VoucherRules.payable(price - discount), "DISCOUNT_LEAVES_UNSUPPORTED_PAYMENT_AMOUNT");
    return new Quote((String) v.get("code"), price, discount, price - discount);
  }

  @Transactional(readOnly = true)
  public Quote quote(UUID learner, ProductType type, UUID product, String code) {
    allow(users.isActiveLearner(learner));
    var offer = offers.offer(type, product);
    check(
        offer.available() && offer.purchasable() && offer.priceVnd() >= 5000,
        "PRODUCT_NOT_PAYABLE");
    return quote(validate(learner, type, product, code, offer.priceVnd(), false), offer.priceVnd());
  }

  /** Caller holds buyer lock; coupon row serializes concurrent quota reservations. */
  public Quote reserve(
      UUID learner, ProductType type, UUID product, String code, long price, UUID order) {
    var v = validate(learner, type, product, code, price, true);
    var q = quote(v, price);
    db.update(
        "insert into"
            + " voucher_redemption(id,voucher_id,learner_id,order_id,base_amount_vnd,discount_vnd,code_snapshot)"
            + " values(?,?,?,?,?,?,?)",
        UUID.randomUUID(),
        v.get("id"),
        learner,
        order,
        price,
        q.discountVnd(),
        q.code());
    return q;
  }

  public void consume(UUID order) {
    db.update(
        "update voucher_redemption set status='CONSUMED',settled_at=now() where order_id=? and"
            + " status='RESERVED'",
        order);
  }

  public void release(UUID order) {
    db.update(
        "update voucher_redemption set status='RELEASED',settled_at=now() where order_id=? and"
            + " status='RESERVED'",
        order);
  }

  public void verifyReplay(UUID order, String code) {
    String actual =
        db.queryForObject(
            "select coalesce((select code_snapshot from voucher_redemption where order_id=?),'')",
            String.class,
            order);
    check(
        actual.equals(code == null || code.isBlank() ? "" : code(code)),
        "IDEMPOTENCY_VOUCHER_MISMATCH");
  }
}
