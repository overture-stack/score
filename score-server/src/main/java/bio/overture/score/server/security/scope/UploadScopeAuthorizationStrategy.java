/*
 * Copyright (c) 2019. Ontario Institute for Cancer Research
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package bio.overture.score.server.security.scope;

import bio.overture.score.server.metadata.MetadataService;
import bio.overture.score.server.repository.auth.KeycloakAuthorizationService;
import bio.overture.score.server.security.AccessDecision;
import bio.overture.score.server.security.authz.AuthZAuthorizationService;
import bio.overture.score.server.security.authz.AuthZServiceTokenAuthentication;
import bio.overture.score.server.security.authz.AuthZUserTokenAuthentication;
import lombok.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;

@Slf4j
public class UploadScopeAuthorizationStrategy extends AbstractScopeAuthorizationStrategy {

  @Autowired private AuthZAuthorizationService authZAuthorizationService;

  @Autowired private KeycloakAuthorizationService keycloakAuthorizationService;

  public UploadScopeAuthorizationStrategy(
      @NonNull String studyPrefix,
      @NonNull String studySuffix,
      @NonNull String systemScope,
      @NonNull MetadataService metadataService,
      @NonNull String provider) {
    super(studyPrefix, studySuffix, systemScope, metadataService, provider);
  }

  /**
   * Checks whether the request may modify (upload, finalize, delete or cancel) an object. The
   * result is logged at INFO level with the requester, object, study, and reason.
   *
   * <p>With the pcglauthz provider, only a user who can edit the object's study, per {@link
   * AuthZAuthorizationService#canEditStudy}, is granted access. Services are always denied.
   */
  public boolean authorize(@NonNull Authentication authentication, @NonNull final String objectId) {
    String studyId = null;
    AccessDecision decision;

    if ("pcglauthz".equalsIgnoreCase(this.getProvider())) {
      if (authentication instanceof AuthZServiceTokenAuthentication) {
        // Verified service token. Services have read-only access and cannot modify data.
        decision = AccessDecision.deny("services have read-only access");
      } else if (authentication instanceof AuthZUserTokenAuthentication) {
        studyId = fetchStudyId(objectId);
        if (studyId == null) {
          decision = AccessDecision.deny("no study found for object");
        } else {
          val claims = ((AuthZUserTokenAuthentication) authentication).getUserClaims();
          decision = authZAuthorizationService.canEditStudy(claims, studyId);
        }
      } else {
        // Fallthrough case for if something unexpected happened and the Authentication object
        // does not match any of the expected types. Deny access to protected resource.
        decision = unsupportedAuthentication(authentication);
      }
    } else {
      decision = checkScopes(authentication, objectId);
    }

    return logAccess("write", objectId, studyId, authentication, decision);
  }
}
