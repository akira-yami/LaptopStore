package org.akira.laptopstore.security.principal;

import lombok.RequiredArgsConstructor;
import org.akira.laptopstore.user.dto.UserCredentialDto;
import org.akira.laptopstore.user.service.UserCredentialService;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserCredentialService userCredentialService;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        return userCredentialService.findByUsername(username)
                .map(this::toUserDetails)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with username: " + username));
    }

    public UserDetails loadUserById(Long id) {
        return userCredentialService.findById(id)
                .map(this::toUserDetails)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with id: " + id));
    }

    private CustomUserDetails toUserDetails(UserCredentialDto credential) {
        List<SimpleGrantedAuthority> authorities = credential.getRoles().stream()
                .map(role -> role.startsWith("ROLE_") ? role : "ROLE_" + role)
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toList());

        return new CustomUserDetails(
                credential.getId(),
                credential.getUsername(),
                credential.getEmail(),
                credential.getPasswordHash(),
                credential.getTokenVersion(),
                credential.getStatus(),
                authorities
        );
    }
}
