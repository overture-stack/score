/*
 * Copyright (c) 2016 The Ontario Institute for Cancer Research. All rights reserved.
 *
 * This program and the accompanying materials are made available under the terms of the GNU Public License v3.0.
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <http://www.gnu.org/licenses/>.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY
 * EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES
 * OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT
 * SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT,
 * INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED
 * TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS;
 * OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER
 * IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN
 * ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package bio.overture.score.server.security.scope;

import bio.overture.score.server.exception.NotRetryableException;
import bio.overture.score.server.metadata.MetadataService;
import bio.overture.score.server.repository.auth.KeycloakAuthorizationService;
import bio.overture.score.server.security.Access;
import bio.overture.score.server.security.AccessDecision;
import bio.overture.score.server.security.authz.AuthZAuthorizationService;
import bio.overture.score.server.security.authz.AuthZServiceTokenAuthentication;
import bio.overture.score.server.security.authz.AuthZUserTokenAuthentication;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import lombok.val;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;

@Slf4j
public class DownloadScopeAuthorizationStrategy extends AbstractScopeAuthorizationStrategy {

  @Autowired private AuthZAuthorizationService authZAuthorizationService;

  @Autowired private KeycloakAuthorizationService keycloakAuthorizationService;

  public DownloadScopeAuthorizationStrategy(
      @NonNull String studyPrefix,
      @NonNull String studySuffix,
      @NonNull String systemScope,
      MetadataService metadataService,
      @NonNull String provider) {
    super(studyPrefix, studySuffix, systemScope, metadataService, provider);
  }

  /**
   * Checks whether the request may download an object. The result is logged at INFO level with the
   * requester, object, study, and reason.
   *
   * <p>Open access objects can be downloaded by any authenticated request. For controlled access
   * objects with the pcglauthz provider, access is granted to:
   *
   * <ul>
   *   <li>a verified service, for every study
   *   <li>a user who can read the object's study, per {@link
   *       AuthZAuthorizationService#canReadStudy}
   * </ul>
   */
  public boolean authorize(@NonNull Authentication authentication, @NonNull String objectId) {
    val fileAccessType = fetchFileAccessType(objectId);
    val accessType = new Access(fileAccessType);

    if (accessType.isOpen()) {
      return logAccess(
          "read", objectId, null, authentication, AccessDecision.grant("open access object"));
    }

    if (accessType.isControlled()) {
      String studyId = null;
      AccessDecision decision;

      if ("pcglauthz".equalsIgnoreCase(this.getProvider())) {
        if (authentication instanceof AuthZServiceTokenAuthentication) {
          // Verified service token. Services can read data from every study.
          decision = AccessDecision.grant("verified service");
        } else if (authentication instanceof AuthZUserTokenAuthentication) {
          studyId = fetchStudyId(objectId);
          if (studyId == null) {
            decision = AccessDecision.deny("no study found for object");
          } else {
            val claims = ((AuthZUserTokenAuthentication) authentication).getUserClaims();
            decision = authZAuthorizationService.canReadStudy(claims, studyId);
          }
        } else {
          // Fallthrough case for if something unexpected happened and the Authentication object
          // does not match any of the expected types. Deny access to protected resource.
          decision = unsupportedAuthentication(authentication);
        }
      } else {
        decision = checkScopes(authentication, objectId);
      }

      return logAccess("read", objectId, studyId, authentication, decision);
    } else {
      val msg =
          String.format(
              "Invalid access type '%s' found in Metadata record for object id: %s",
              fileAccessType, objectId);
      log.error(msg);
      throw new NotRetryableException(new IllegalArgumentException(msg));
    }
  }
}
