package bio.overture.score.server.security;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bio.overture.score.server.metadata.MetadataEntity;
import bio.overture.score.server.metadata.MetadataService;
import bio.overture.score.server.security.authz.AuthZAuthorizationService;
import bio.overture.score.server.security.authz.AuthZServiceTokenAuthentication;
import bio.overture.score.server.security.authz.AuthZServiceTokenCredentials;
import bio.overture.score.server.security.authz.AuthZUserClaims;
import bio.overture.score.server.security.authz.AuthZUserTokenAuthentication;
import bio.overture.score.server.security.scope.DownloadScopeAuthorizationStrategy;
import java.util.Collections;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;

/** Download (read) authorization with the PCGL AuthZ provider. */
public class DownloadScopeAuthZStrategyTest {

  private static final String STUDY = "STUDY-A";
  private static final String OTHER_STUDY = "STUDY-B";
  private static final String CONTROLLED_ID = "controlled-1";
  private static final String OPEN_ID = "open-1";

  private DownloadScopeAuthorizationStrategy strategy;

  @Before
  public void setUp() {
    MetadataService metadataService = mock(MetadataService.class);
    when(metadataService.getEntity(CONTROLLED_ID))
        .thenReturn(
            MetadataEntity.builder()
                .id(CONTROLLED_ID)
                .projectCode(STUDY)
                .access("controlled")
                .build());
    when(metadataService.getEntity(OPEN_ID))
        .thenReturn(
            MetadataEntity.builder().id(OPEN_ID).projectCode(OTHER_STUDY).access("open").build());

    strategy = new DownloadScopeAuthorizationStrategy("", "", "", metadataService, "pcglauthz");
    ReflectionTestUtils.setField(
        strategy, "authZAuthorizationService", new AuthZAuthorizationService());
  }

  @Test
  public void verifiedServiceCanReadControlled() {
    var service =
        new AuthZServiceTokenAuthentication(
            new AuthZServiceTokenCredentials("some-service", "token"), Collections.emptyList());

    assertTrue(strategy.authorize(service, CONTROLLED_ID));
  }

  @Test
  public void dataAdminCanReadControlled() {
    assertTrue(strategy.authorize(user(true, List.of(), List.of()), CONTROLLED_ID));
  }

  @Test
  public void userWithReadableStudyCanReadControlled() {
    assertTrue(strategy.authorize(user(false, List.of(), List.of(STUDY)), CONTROLLED_ID));
  }

  @Test
  public void userWithEditableStudyCanReadControlled() {
    assertTrue(strategy.authorize(user(false, List.of(STUDY), List.of()), CONTROLLED_ID));
  }

  @Test
  public void userWithOtherStudyCannotReadControlled() {
    assertFalse(
        strategy.authorize(user(false, List.of(OTHER_STUDY), List.of(OTHER_STUDY)), CONTROLLED_ID));
  }

  @Test
  public void anyUserCanReadOpen() {
    assertTrue(strategy.authorize(user(false, List.of(), List.of()), OPEN_ID));
  }

  @Test
  public void unsupportedAuthenticationCannotReadControlled() {
    assertFalse(strategy.authorize(new TestingAuthenticationToken("someone", "pw"), CONTROLLED_ID));
  }

  private static AuthZUserTokenAuthentication user(
      boolean dataAdmin, List<String> editableStudies, List<String> readableStudies) {
    var claims =
        AuthZUserClaims.builder()
            .sub("user-1")
            .dataAdmin(dataAdmin)
            .editableStudies(editableStudies)
            .readableStudies(readableStudies)
            .groups(List.of())
            .build();
    return new AuthZUserTokenAuthentication("bearer", claims, Collections.emptyList());
  }
}
