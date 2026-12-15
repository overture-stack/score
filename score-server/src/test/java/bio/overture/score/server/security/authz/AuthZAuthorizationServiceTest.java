package bio.overture.score.server.security.authz;

import static org.assertj.core.api.Assertions.assertThat;

import bio.overture.score.server.security.AccessDecision;
import java.util.List;
import org.junit.Test;

public class AuthZAuthorizationServiceTest {

  private static final String STUDY = "STUDY-A";

  private final AuthZAuthorizationService service = new AuthZAuthorizationService();

  private static AuthZUserClaims claims(
      boolean dataAdmin, List<String> editableStudies, List<String> readableStudies) {
    return AuthZUserClaims.builder()
        .sub("user-1")
        .dataAdmin(dataAdmin)
        .editableStudies(editableStudies)
        .readableStudies(readableStudies)
        .groups(List.of())
        .build();
  }

  @Test
  public void isAdmin() {
    assertThat(service.isAdmin(claims(true, List.of(), List.of()))).isTrue();
    assertThat(service.isAdmin(claims(false, List.of(), List.of()))).isFalse();
  }

  @Test
  public void canEditStudy() {
    assertThat(service.canEditStudy(claims(true, List.of(), List.of()), STUDY))
        .isEqualTo(AccessDecision.grant("data_admin"));
    assertThat(service.canEditStudy(claims(false, List.of(STUDY), List.of()), STUDY))
        .isEqualTo(AccessDecision.grant("study in editable_studies"));
    assertThat(service.canEditStudy(claims(false, List.of(), List.of(STUDY)), STUDY))
        .isEqualTo(AccessDecision.deny("study not in editable_studies"));
  }

  @Test
  public void canReadStudy() {
    assertThat(service.canReadStudy(claims(true, List.of(), List.of()), STUDY))
        .isEqualTo(AccessDecision.grant("data_admin"));
    assertThat(service.canReadStudy(claims(false, List.of(), List.of(STUDY)), STUDY))
        .isEqualTo(AccessDecision.grant("study in readable_studies"));
    assertThat(service.canReadStudy(claims(false, List.of(STUDY), List.of()), STUDY))
        .isEqualTo(AccessDecision.grant("study in editable_studies"));
    assertThat(service.canReadStudy(claims(false, List.of(), List.of("OTHER")), STUDY))
        .isEqualTo(AccessDecision.deny("study not in readable_studies or editable_studies"));
  }
}
