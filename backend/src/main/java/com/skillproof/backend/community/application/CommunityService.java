package com.skillproof.backend.community.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.community.infrastructure.CommunityJdbcRepository;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Content authoring, catalog reads and learner feedback use cases. */
@Service
public class CommunityService {
  private final CommunityJdbcRepository repository;
  private final CommunityAccessPolicy access;

  public CommunityService(CommunityJdbcRepository repository, CommunityAccessPolicy access) {
    this.repository = repository;
    this.access = access;
  }

  @Transactional
  public UUID create(AuthenticatedActor actor, Map<String, Object> body) {
    String type = RequestValues.requiredText(body, "contentType", 24);
    String visibility = String.valueOf(body.getOrDefault("visibility", "PUBLIC"));
    if (!List.of("PRACTICE", "ARTICLE", "DISCUSSION", "QUIZ").contains(type)
        || !List.of("PUBLIC", "PRIVATE", "INVITE_ONLY", "PAID").contains(visibility)) {
      throw BusinessException.badRequest("INVALID_COMMUNITY_CONTENT", "Unsupported type or visibility");
    }
    long accessPrice = RequestValues.longValue(body, "accessPriceMinor", 0, 0, Long.MAX_VALUE);
    if (!"PAID".equals(visibility) && accessPrice != 0) {
      throw BusinessException.badRequest("UNEXPECTED_ACCESS_PRICE", "Only paid content may have a price");
    }
    return repository.create(actor.userId(), RequestValues.uuid(body, "linkedLibraryResourceId", false),
        type, RequestValues.requiredText(body, "title", 200), visibility, accessPrice,
        RequestValues.requiredText(body, "body", 200000));
  }

  @Transactional
  public UUID revision(AuthenticatedActor actor, UUID contentId, Map<String, Object> body) {
    access.requireAuthor(actor, contentId);
    return repository.revision(contentId, actor.userId(), RequestValues.requiredText(body, "body", 200000));
  }

  @Transactional
  public void addQuestion(AuthenticatedActor actor, UUID revisionId, Map<String, Object> body) {
    UUID contentId = repository.contentForRevision(revisionId);
    access.requireAuthor(actor, contentId);
    UUID questionVersionId = RequestValues.uuid(body, "questionVersionId", true);
    if (!repository.canUseQuestionVersion(questionVersionId, actor.userId())) {
      throw BusinessException.forbidden("QUESTION_VERSION_NOT_USABLE",
          "Question version must be approved and public or owned by you");
    }
    repository.linkQuestion(revisionId, questionVersionId,
        (int) RequestValues.longValue(body, "position", 1, 1, Integer.MAX_VALUE),
        RequestValues.decimal(body, "points", BigDecimal.ONE,
            BigDecimal.valueOf(.01), BigDecimal.valueOf(100000)).doubleValue());
  }

  @Transactional
  public void submit(AuthenticatedActor actor, UUID contentId, UUID revisionId) {
    access.requireAuthor(actor, contentId);
    repository.submit(contentId, revisionId);
  }

  @Transactional
  public void addMedia(AuthenticatedActor actor, UUID contentId, Map<String, Object> body) {
    access.requireAuthor(actor, contentId);
    if (!repository.hasEditableRevision(contentId, actor.userId())) {
      throw BusinessException.conflict("CONTENT_NOT_EDITABLE", "Create a draft revision before attaching media");
    }
    UUID mediaId = RequestValues.uuid(body, "mediaAssetId", true);
    if (!repository.usableMedia(mediaId, actor.userId())) {
      throw BusinessException.forbidden("MEDIA_NOT_USABLE", "Media must be owned by you or public and available");
    }
    repository.addMedia(contentId, mediaId, RequestValues.requiredText(body, "usageType", 24),
        (int) RequestValues.longValue(body, "position", 1, 1, Integer.MAX_VALUE));
  }

  public List<Map<String, Object>> browse(String query, int limit) {
    return repository.browse(query, Math.min(100, Math.max(1, limit)));
  }

  public Map<String,Object> detail(AuthenticatedActor actor,UUID contentId) {
    access.requireCanInteract(actor,contentId);
    Map<String,Object> detail=repository.publicDetail(contentId);
    Map<String,Object> result=new java.util.LinkedHashMap<>(detail);
    result.put("questions",repository.revisionQuestions((UUID)detail.get("revision_id")));
    result.put("media",repository.media(contentId));
    return result;
  }

  public List<Map<String,Object>> reviews(AuthenticatedActor actor,UUID contentId,int limit,int offset) {
    access.requireCanInteract(actor,contentId);
    return repository.visibleReviews(contentId,Math.min(100,Math.max(1,limit)),Math.max(0,offset));
  }

  public List<Map<String,Object>> comments(AuthenticatedActor actor,UUID contentId,int limit,int offset) {
    access.requireCanInteract(actor,contentId);
    return repository.visibleComments(contentId,Math.min(100,Math.max(1,limit)),Math.max(0,offset));
  }

  @Transactional
  public UUID reviewContent(AuthenticatedActor actor, UUID contentId, Map<String, Object> body) {
    access.requireCanInteract(actor, contentId);
    if (actor.userId().equals(repository.creator(contentId))) {
      throw BusinessException.conflict("SELF_REVIEW_NOT_ALLOWED", "Authors cannot review their own content");
    }
    int rating = (int) RequestValues.longValue(body, "rating", 0, 1, 5);
    return repository.review(contentId, actor.userId(), rating,
        RequestValues.optionalText(body, "body", 10000));
  }

  @Transactional
  public UUID comment(AuthenticatedActor actor, UUID contentId, Map<String, Object> body) {
    access.requireCanInteract(actor, contentId);
    UUID parentCommentId = RequestValues.uuid(body, "parentCommentId", false);
    if (parentCommentId != null && !repository.parentCommentBelongs(parentCommentId, contentId)) {
      throw BusinessException.badRequest("COMMENT_PARENT_MISMATCH", "Parent comment must belong to this content");
    }
    return repository.comment(contentId, actor.userId(), parentCommentId,
        RequestValues.requiredText(body, "body", 10000));
  }

  @Transactional
  public UUID report(AuthenticatedActor actor, Map<String, Object> body) {
    UUID contentId = RequestValues.uuid(body, "contentId", false);
    UUID reviewId = RequestValues.uuid(body, "reviewId", false);
    if ((contentId == null) == (reviewId == null)) {
      throw BusinessException.badRequest("REPORT_TARGET_REQUIRED", "Specify exactly one contentId or reviewId");
    }
    if (contentId == null) contentId = repository.reviewContentId(reviewId);
    access.requireCanInteract(actor, contentId);
    return repository.report(actor.userId(), RequestValues.uuid(body, "contentId", false), reviewId,
        RequestValues.requiredText(body, "reasonCode", 40));
  }
}

