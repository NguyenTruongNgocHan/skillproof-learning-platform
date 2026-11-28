package com.skillproof.backend.community.api;

import com.skillproof.backend.community.application.CommunityService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Authoring and catalog HTTP endpoints for community content. */
@RestController
@RequestMapping("/api/v1")
public class CommunityContentController {
  private final CommunityService community;
  public CommunityContentController(CommunityService community) { this.community = community; }

  @PostMapping("/community/content")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> create(@AuthenticationPrincipal AuthenticatedActor actor,
      @RequestBody Map<String, Object> body) {
    return Map.of("contentId", community.create(actor, body));
  }

  @PostMapping("/community/content/{id}/media")
  public Map<String, Object> attachMedia(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id, @RequestBody Map<String, Object> body) {
    community.addMedia(actor, id, body);
    return Map.of("attached", true);
  }

  @PostMapping("/community/content/{id}/revisions")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> createRevision(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id, @RequestBody Map<String, Object> body) {
    return Map.of("revisionId", community.revision(actor, id, body));
  }

  @PostMapping("/community/revisions/{id}/questions")
  public Map<String, Object> addQuestion(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id, @RequestBody Map<String, Object> body) {
    community.addQuestion(actor, id, body);
    return Map.of("added", true);
  }

  @PostMapping("/community/content/{id}/revisions/{revisionId}/submit")
  public Map<String, Object> submitForReview(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id, @PathVariable UUID revisionId) {
    community.submit(actor, id, revisionId);
    return Map.of("status", "PENDING_REVIEW");
  }

  @GetMapping("/community/content")
  public List<Map<String, Object>> browse(@RequestParam(required = false) String q,
      @RequestParam(defaultValue = "30") int limit) {
    return community.browse(q, limit);
  }

  @GetMapping("/community/content/{id}")
  public Map<String,Object> detail(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID id) {
    return community.detail(actor,id);
  }

  @GetMapping("/community/content/{id}/reviews")
  public List<Map<String,Object>> reviews(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID id,
      @RequestParam(defaultValue="30") int limit,@RequestParam(defaultValue="0") int offset) {
    return community.reviews(actor,id,limit,offset);
  }

  @GetMapping("/community/content/{id}/comments")
  public List<Map<String,Object>> comments(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID id,
      @RequestParam(defaultValue="30") int limit,@RequestParam(defaultValue="0") int offset) {
    return community.comments(actor,id,limit,offset);
  }
}

