package org.akira.laptopstore.security.oauth2;

import org.springframework.security.web.authentication.AuthenticationFailureHandler;

/** Marker interface allowing auth module to supply OAuth2 failure handling without cyclic security->auth imports. */
public interface OAuth2LoginFailureHandler extends AuthenticationFailureHandler {
}
