package com.skillproof.backend.media.api;

import com.skillproof.backend.media.application.MediaService;
import java.util.UUID;
import org.springframework.core.io.*;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/question-media")
public class AdminQuestionMediaController {
  private final MediaService media;

  public AdminQuestionMediaController(MediaService m) {
    media = m;
  }

  @GetMapping("/{id}")
  public ResponseEntity<Resource> download(
      Authentication a, @PathVariable UUID id, @RequestParam String reason) {
    var d = media.reviewQuestionDownload((UUID) a.getPrincipal(), id, reason);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(d.mime()))
        .contentLength(d.size())
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename(d.filename(), java.nio.charset.StandardCharsets.UTF_8)
                .build()
                .toString())
        .body(new InputStreamResource(media.open(d.key())));
  }
}
