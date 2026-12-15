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

import static bio.overture.score.server.util.Scopes.extractGrantedScopes;
import static bio.overture.score.server.util.Scopes.extractGrantedScopesFromRpt;

import bio.overture.score.server.exception.NotRetryableException;
import bio.overture.score.server.metadata.MetadataService;
import bio.overture.score.server.repository.auth.KeycloakAuthorizationService;
import bio.overture.score.server.security.AccessDecision;
import bio.overture.score.server.security.KeycloakPermission;
import bio.overture.score.server.security.Requester;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import lombok.val;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@Slf4j
@Getter
@RequiredArgsConstructor
public abstract class AbstractScopeAuthorizationStrategy {

  @NonNull private final String studyPrefix;
  @NonNull private final String studySuffix;
  @NonNull private final String systemScope;
  @NonNull private final MetadataService metadataService;
  @NonNull private final String provider;

  @Autowired private KeycloakAuthorizationService keycloakAuthorizationService;

  public abstract boolean authorize(Authentication authentication, String objectId);

  protected boolean verifyOneOfSystemScope(@NonNull Set<String> grantedScopes) {
    return grantedScopes.stream().anyMatch(s -> s.equalsIgnoreCase(getSystemScope()));
  }

  protected boolean verifyOneOfStudyScope(
      @NonNull Set<String> grantedScopes, @NonNull final String objectId) {
    val studyScope = getStudyScope(fetchStudyId(objectId));
    return grantedScopes.stream().anyMatch(studyScope::equalsIgnoreCase);
  }

  /**
   * Retrieve project code from Metadata Service for specific object id
   *
   * @param objectId The id of the file that we want to upload/download.
   * @return The id of the study that the file part of.
   */
  protected String fetchStudyId(@NonNull final String objectId) {
    // makes a query to meta service to retrieve project code for the given object id
    val entity = metadataService.getEntity(objectId);
    if (entity != null) {
      val studyId = entity.getProjectCode();
      log.info("Fetched studyId '{}' for objectId '{}'", studyId, objectId);
      return studyId;
    } else {
      val msg = String.format("Failed to retrieve metadata for objectId: %s", objectId);
      log.error(msg);
      throw new NotRetryableException(new IllegalArgumentException(msg));
    }
  }

  /**
   * Retrieve access type for the given file
   *
   * @param objectId The id of the file to get the access type for.
   * @return The access type of the file.
   */
  protected String fetchFileAccessType(@NonNull final String objectId) {
    // makes a query to meta service to retrieve project code for the given object id
    val entity = metadataService.getEntity(objectId);
    if (entity != null) {
      return entity.getAccess();
    } else {
      val msg = String.format("Failed to retrieve metadata for objectId: %s", objectId);
      log.error(msg);
      throw new NotRetryableException(new IllegalArgumentException(msg));
    }
  }

  /**
   * Scope based check used by the upstream Keycloak and Ego providers: a system scope grants access
   * to every object, otherwise the scope for the object's study is required. The study is only
   * looked up when no system scope is present.
   */
  protected AccessDecision checkScopes(
      @NonNull Authentication authentication, @NonNull String objectId) {
    val grantedScopes = getGrantedScopes(authentication);
    if (verifyOneOfSystemScope(grantedScopes)) {
      return AccessDecision.grant("has system scope");
    }
    if (verifyOneOfStudyScope(grantedScopes, objectId)) {
      return AccessDecision.grant("has study scope");
    }
    return AccessDecision.deny("missing study or system scope");
  }

  protected static AccessDecision unsupportedAuthentication(
      @NonNull Authentication authentication) {
    return AccessDecision.deny(
        "unsupported authentication type " + authentication.getClass().getSimpleName());
  }

  /**
   * Logs the outcome of an object access check at INFO level with the requester, object, study
   * (when known), and reason, and returns whether access was granted.
   */
  protected static boolean logAccess(
      @NonNull String accessType,
      @NonNull String objectId,
      String studyId,
      @NonNull Authentication authentication,
      @NonNull AccessDecision decision) {
    log.info(
        "Object {} access {} - objectId={} studyId={} {} reason={}",
        accessType,
        decision.isGranted() ? "granted" : "denied",
        objectId,
        studyId == null ? "-" : studyId,
        Requester.describe(authentication),
        decision.getReason());
    return decision.isGranted();
  }

  private String getStudyScope(@NonNull String studyId) {
    return getStudyPrefix() + studyId + getStudySuffix();
  }

  protected Set<String> getGrantedScopes(Authentication authentication) {
    Set<String> grantedScopes;
    if ("keycloak".equalsIgnoreCase(this.getProvider())
        && authentication instanceof JwtAuthenticationToken) {
      val authGrants =
          keycloakAuthorizationService.fetchAuthorizationGrants(
              ((JwtAuthenticationToken) authentication).getToken().getTokenValue());

      grantedScopes = extractGrantedScopesFromRpt(authGrants);
    } else {
      grantedScopes = extractGrantedScopes(authentication);
    }
    return grantedScopes;
  }

  public static Set<String> extractGrantedScopesFromRpt(List<KeycloakPermission> permissionList) {
    Set<String> grantedScopes = new HashSet();

    permissionList.stream()
        .filter(perm -> perm.getScopes() != null)
        .forEach(
            permission -> {
              permission.getScopes().stream()
                  .forEach(
                      scope -> {
                        val fullScope = permission.getRsname() + "." + scope;
                        grantedScopes.add(fullScope);
                      });
            });

    return grantedScopes;
  }
}
