package bio.overture.score.server.security.authz;

import bio.overture.score.server.security.AccessDecision;
import org.springframework.stereotype.Service;

@Service
public class AuthZAuthorizationService {

  /**
   * Determine from AuthZUserClaims if a user is an admin.
   *
   * @param claims
   * @return
   */
  public boolean isAdmin(AuthZUserClaims claims) {
    return claims.isDataAdmin();
  }

  /**
   * A user can edit a study if they have that study in their `editable_studies` list, or they are
   * an admin
   */
  public AccessDecision canEditStudy(AuthZUserClaims claims, String studyId) {
    if (isAdmin(claims)) {
      return AccessDecision.grant("data_admin");
    }
    if (claims.getEditableStudies().contains(studyId)) {
      return AccessDecision.grant("study in editable_studies");
    }
    return AccessDecision.deny("study not in editable_studies");
  }

  /**
   * A user can read a study if they have that study in their `readable_studies` or
   * `editable_studies` list, or they are an admin
   */
  public AccessDecision canReadStudy(AuthZUserClaims claims, String studyId) {
    if (isAdmin(claims)) {
      return AccessDecision.grant("data_admin");
    }
    if (claims.getReadableStudies().contains(studyId)) {
      return AccessDecision.grant("study in readable_studies");
    }
    // Editable studies are included so that read access never depends on AuthZ also listing a
    // study the user can edit as readable.
    if (claims.getEditableStudies().contains(studyId)) {
      return AccessDecision.grant("study in editable_studies");
    }
    return AccessDecision.deny("study not in readable_studies or editable_studies");
  }
}
