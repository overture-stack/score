package bio.overture.score.server.security;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import bio.overture.score.server.metadata.MetadataEntity;
import bio.overture.score.server.metadata.MetadataService;
import bio.overture.score.server.security.authz.AuthZAuthorizationService;
import bio.overture.score.server.security.authz.AuthZServiceTokenAuthentication;
import bio.overture.score.server.security.authz.AuthZServiceTokenCredentials;
import bio.overture.score.server.security.authz.AuthZUserClaims;
import bio.overture.score.server.security.authz.AuthZUserTokenAuthentication;
import bio.overture.score.server.security.scope.UploadScopeAuthorizationStrategy;
import java.util.Collections;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** Upload (modify) authorization with the PCGL AuthZ provider. */
public class UploadScopeAuthZStrategyTest {

  private static final String STUDY = "STUDY-A";
  private static final String OTHER_STUDY = "STUDY-B";
  private static final String OBJECT_ID = "object-1";

  private MetadataService metadataService;
  private UploadScopeAuthorizationStrategy strategy;

  @Before
  public void setUp() {
    metadataService = mock(MetadataService.class);
    when(metadataService.getEntity(OBJECT_ID))
        .thenReturn(MetadataEntity.builder().id(OBJECT_ID).projectCode(STUDY).build());

    strategy = new UploadScopeAuthorizationStrategy("", "", "", metadataService, "pcglauthz");
    ReflectionTestUtils.setField(
        strategy, "authZAuthorizationService", new AuthZAuthorizationService());
  }

  @Test
  public void verifiedServiceCannotModify() {
    var service =
        new AuthZServiceTokenAuthentication(
            new AuthZServiceTokenCredentials("some-service", "token"), Collections.emptyList());

    assertFalse(strategy.authorize(service, OBJECT_ID));
    verifyNoInteractions(metadataService);
  }

  @Test
  public void dataAdminCanModify() {
    assertTrue(strategy.authorize(user(true, List.of(), List.of()), OBJECT_ID));
  }

  @Test
  public void userWithEditableStudyCanModify() {
    assertTrue(strategy.authorize(user(false, List.of(STUDY), List.of()), OBJECT_ID));
  }

  @Test
  public void userWithReadableStudyOnlyCannotModify() {
    assertFalse(strategy.authorize(user(false, List.of(), List.of(STUDY)), OBJECT_ID));
  }

  @Test
  public void userWithOtherEditableStudyCannotModify() {
    assertFalse(strategy.authorize(user(false, List.of(OTHER_STUDY), List.of()), OBJECT_ID));
  }

  @Test
  public void unsupportedAuthenticationCannotModify() {
    assertFalse(
        strategy.authorize(
            new org.springframework.security.authentication.TestingAuthenticationToken(
                "someone", "pw"),
            OBJECT_ID));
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
