package com.skillproof.backend.media;

import static org.junit.jupiter.api.Assertions.*;

import com.skillproof.backend.media.domain.MediaSignature;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class SupportedAudioSignatureTest {
  @Test
  void m4aIsAudioRatherThanVideo() {
    assertEquals(
        "audio/mp4",
        MediaSignature.detect(new byte[] {0, 0, 0, 24, 102, 116, 121, 112, 77, 52, 65, 32}));
  }

  @Test
  void flacAndAdtsAreIdentified() {
    assertEquals(
        "audio/flac", MediaSignature.detect("fLaCmetadata".getBytes(StandardCharsets.US_ASCII)));
    assertEquals("audio/aac", MediaSignature.detect(new byte[] {(byte) 255, (byte) 241, 80, 0}));
  }

  @Test
  void arbitraryTextCannotMasqueradeAsMedia() {
    assertThrows(
        com.skillproof.backend.common.exception.BadRequestException.class,
        () -> MediaSignature.detect("file.exe".getBytes(StandardCharsets.US_ASCII)));
  }
}
