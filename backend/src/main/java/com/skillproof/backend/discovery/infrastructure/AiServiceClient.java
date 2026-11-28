package com.skillproof.backend.discovery.infrastructure;

import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Internal-only bridge to the local Python ranking and Ollama RAG service. */
@Component
public class AiServiceClient {
  private final RestClient client;
  private final String token;

  public AiServiceClient(
      @Value("${skillproof.ai.base-url:}") String baseUrl,
      @Value("${skillproof.ai.internal-token:}") String token,
      @Value("${skillproof.ai.read-timeout-seconds:100}") int timeoutSeconds) {
    this.token=token==null?"":token.trim();
    var http=java.net.http.HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    var factory=new JdkClientHttpRequestFactory(http);
    factory.setReadTimeout(Duration.ofSeconds(Math.max(5,timeoutSeconds)));
    String root=baseUrl==null?"":baseUrl.trim().replaceAll("/+$","");
    this.client=RestClient.builder()
        .requestFactory(factory)
        .baseUrl(root.isBlank()?"http://127.0.0.1:1":root)
        .build();
  }

  public boolean configured(){return !token.isBlank()&&!token.equals("local-ai-token-change-me");}
  @SuppressWarnings("unchecked")
  public Map<String,Object> recommend(Map<String,Object> payload) {
    return client.post().uri("/internal/recommendations?model=hybrid")
        .header("X-SkillProof-Internal-Token",token).body(payload).retrieve().body(Map.class);
  }
  @SuppressWarnings("unchecked")
  public Map<String,Object> chat(Map<String,Object> payload) {
    return client.post().uri("/internal/chat")
        .header("X-SkillProof-Internal-Token",token).body(payload).retrieve().body(Map.class);
  }
}
