package org.akira.laptopstore.security.oauth2;

import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

/** Marker interface allowing auth module to supply OAuth2 success handling without cyclic security->auth imports. */
public interface OAuth2LoginSuccessHandler extends AuthenticationSuccessHandler {
}
