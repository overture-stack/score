package bio.overture.score.server.metadata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import bio.overture.score.server.config.PCGLAuthZConfig;
import bio.overture.score.server.exception.IdNotFoundException;
import bio.overture.score.server.security.authz.AuthZRestClient;
import org.junit.Before;
import org.junit.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

/** Service token refresh when the Metadata Service (file-manager) rejects the stored token. */
public class MetadataServiceTokenRetryTest {

  private static final String METADATA_URL = "http://metadata.local";
  private static final String SERVICE_ID = "file-transfer";
  private static final String OLD_TOKEN = "old-token";
  private static final String NEW_TOKEN = "new-token";
  private static final String OBJECT_ID = "object-1";
  private static final String STUDY_ID = "STUDY-A";

  private static final String ENTITY_URL = METADATA_URL + "/entities/" + OBJECT_ID;
  private static final String FILE_URL =
      METADATA_URL + "/studies/" + STUDY_ID + "/files/" + OBJECT_ID;

  private AuthZRestClient authZRestClient;
  private MetadataService metadataService;
  private MockRestServiceServer server;

  @Before
  public void setUp() {
    authZRestClient = mock(AuthZRestClient.class);
    // The first token handed out is stale; after it is cleared, a fresh one is issued.
    when(authZRestClient.getServiceVerificationToken()).thenReturn(OLD_TOKEN, NEW_TOKEN);

    PCGLAuthZConfig authZConfig = new PCGLAuthZConfig();
    authZConfig.setServiceId(SERVICE_ID);

    metadataService = new MetadataService(authZRestClient);
    ReflectionTestUtils.setField(metadataService, "pcglAuthZConfig", authZConfig);
    ReflectionTestUtils.setField(metadataService, "metadataUrl", METADATA_URL);

    RestTemplate restTemplate =
        (RestTemplate) ReflectionTestUtils.getField(metadataService, "restTemplate");
    server = MockRestServiceServer.bindTo(restTemplate).build();
  }

  private void expectRejected(String url, String token, HttpStatus status) {
    server
        .expect(requestTo(url))
        .andExpect(header("X-Service-Id", SERVICE_ID))
        .andExpect(header("X-Service-Token", token))
        .andRespond(withStatus(status));
  }

  private void expectOk(String url, String token, String body) {
    server
        .expect(requestTo(url))
        .andExpect(header("X-Service-Token", token))
        .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
  }

  @Test
  public void getEntity_forbidden_refreshesTokenAndRetries() {
    expectRejected(ENTITY_URL, OLD_TOKEN, HttpStatus.FORBIDDEN);
    expectOk(ENTITY_URL, NEW_TOKEN, "{\"id\": \"" + OBJECT_ID + "\"}");

    MetadataEntity entity = metadataService.getEntity(OBJECT_ID);

    assertThat(entity.getId()).isEqualTo(OBJECT_ID);
    verify(authZRestClient, times(1)).clearServiceVerificationToken();
    server.verify();
  }

  @Test
  public void getEntity_unauthorized_refreshesTokenAndRetries() {
    expectRejected(ENTITY_URL, OLD_TOKEN, HttpStatus.UNAUTHORIZED);
    expectOk(ENTITY_URL, NEW_TOKEN, "{\"id\": \"" + OBJECT_ID + "\"}");

    assertThat(metadataService.getEntity(OBJECT_ID).getId()).isEqualTo(OBJECT_ID);
    verify(authZRestClient, times(1)).clearServiceVerificationToken();
    server.verify();
  }

  @Test
  public void getFile_forbidden_refreshesTokenAndRetries() {
    expectRejected(FILE_URL, OLD_TOKEN, HttpStatus.FORBIDDEN);
    expectOk(FILE_URL, NEW_TOKEN, "{\"objectId\": \"" + OBJECT_ID + "\"}");

    assertThat(metadataService.getFile(STUDY_ID, OBJECT_ID)).isNotNull();
    verify(authZRestClient, times(1)).clearServiceVerificationToken();
    server.verify();
  }

  @Test
  public void getEntity_forbiddenWithFreshToken_givesUpAfterOneRetry() {
    expectRejected(ENTITY_URL, OLD_TOKEN, HttpStatus.FORBIDDEN);
    expectRejected(ENTITY_URL, NEW_TOKEN, HttpStatus.FORBIDDEN);

    assertThatThrownBy(() -> metadataService.getEntity(OBJECT_ID))
        .isInstanceOf(HttpClientErrorException.Forbidden.class);
    server.verify();
  }

  @Test
  public void getEntity_notFound_doesNotRetryOrClearToken() {
    expectRejected(ENTITY_URL, OLD_TOKEN, HttpStatus.NOT_FOUND);

    assertThatThrownBy(() -> metadataService.getEntity(OBJECT_ID))
        .isInstanceOf(IdNotFoundException.class);
    verify(authZRestClient, never()).clearServiceVerificationToken();
    server.verify();
  }
}
