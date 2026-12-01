package org.akira.laptopstore.user.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.akira.laptopstore.security.principal.CustomUserDetails;
import org.akira.laptopstore.user.dto.*;
import org.akira.laptopstore.user.service.AddressService;
import org.akira.laptopstore.user.service.UserEmailVerificationService;
import org.akira.laptopstore.user.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final AddressService addressService;
    private final UserEmailVerificationService emailVerificationService;

    @GetMapping
    public ResponseEntity<UserProfileResponse> getProfile(@AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(userService.getProfile(userDetails.getId()));
    }

    @PatchMapping
    public ResponseEntity<UserProfileResponse> updateProfile(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody UpdateProfileRequest request
    ) {
        return ResponseEntity.ok(userService.updateProfile(userDetails.getId(), request));
    }

    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UserProfileResponse> uploadAvatar(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestPart("file") MultipartFile file
    ) {
        return ResponseEntity.ok(userService.uploadAvatar(userDetails.getId(), file));
    }

    @PostMapping("/email/send-otp")
    public ResponseEntity<SendEmailOtpResponse> sendEmailOtp(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody SendEmailOtpRequest request
    ) {
        return ResponseEntity.ok(emailVerificationService.sendEmailOtp(userDetails.getId(), request));
    }

    @PostMapping("/email/verify-otp")
    public ResponseEntity<UserProfileResponse> verifyEmailOtp(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody VerifyEmailOtpRequest request
    ) {
        return ResponseEntity.ok(emailVerificationService.verifyEmailOtp(userDetails.getId(), request));
    }

    @PostMapping("/password/send-otp")
    public ResponseEntity<SendEmailOtpResponse> sendPasswordChangeOtp(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody SendEmailOtpRequest request
    ) {
        return ResponseEntity.ok(emailVerificationService.sendPasswordChangeOtp(userDetails.getId(), request));
    }

    @PostMapping("/password")
    public ResponseEntity<Map<String, String>> changePassword(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody ChangePasswordRequest request
    ) {
        emailVerificationService.changePassword(userDetails.getId(), request);
        return ResponseEntity.ok(Map.of("message", "Đổi mật khẩu thành công."));
    }

    @GetMapping("/addresses")
    public ResponseEntity<List<AddressResponse>> getAddresses(@AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(addressService.getUserAddresses(userDetails.getId()));
    }

    @GetMapping("/addresses/{id}")
    public ResponseEntity<AddressResponse> getAddressById(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable Long id
    ) {
        return ResponseEntity.ok(addressService.getAddressById(userDetails.getId(), id));
    }

    @PostMapping("/addresses")
    public ResponseEntity<AddressResponse> createAddress(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody CreateAddressRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(addressService.createAddress(userDetails.getId(), request));
    }

    @PatchMapping("/addresses/{id}")
    public ResponseEntity<AddressResponse> updateAddress(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable Long id,
            @Valid @RequestBody UpdateAddressRequest request
    ) {
        return ResponseEntity.ok(addressService.updateAddress(userDetails.getId(), id, request));
    }

    @DeleteMapping("/addresses/{id}")
    public ResponseEntity<Void> deleteAddress(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable Long id
    ) {
        addressService.deleteAddress(userDetails.getId(), id);
        return ResponseEntity.noContent().build();
    }
}
