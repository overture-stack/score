package bio.overture.score.server.security;

import bio.overture.score.server.security.authz.AuthZServiceTokenAuthentication;
import bio.overture.score.server.security.authz.AuthZUserTokenAuthentication;
import lombok.NonNull;
import org.springframework.security.core.Authentication;

/** Identifies who made a request, for authorization log messages. */
public final class Requester {

  private Requester() {}

  /**
   * Describes the authenticated requester as a `key=value` pair. Credentials are never included.
   *
   * <ul>
   *   <li>`service={serviceId}` for a verified AuthZ service
   *   <li>`user={sub}` for an AuthZ user
   *   <li>`principal={name}` for any other authentication type
   * </ul>
   */
  public static String describe(@NonNull Authentication authentication) {
    if (authentication instanceof AuthZServiceTokenAuthentication) {
      return "service=" + authentication.getPrincipal();
    }
    if (authentication instanceof AuthZUserTokenAuthentication) {
      return "user=" + ((AuthZUserTokenAuthentication) authentication).getUserClaims().getSub();
    }
    return "principal=" + authentication.getName();
  }
}
