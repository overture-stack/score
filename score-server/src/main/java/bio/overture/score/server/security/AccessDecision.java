package bio.overture.score.server.security;

import lombok.Value;

/** The result of an authorization check, with a short human readable reason for logging. */
@Value
public class AccessDecision {

  boolean granted;
  String reason;

  public static AccessDecision grant(String reason) {
    return new AccessDecision(true, reason);
  }

  public static AccessDecision deny(String reason) {
    return new AccessDecision(false, reason);
  }
}
