package org.akira.laptopstore.user.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.akira.laptopstore.security.CustomAccessDeniedHandler;
import org.akira.laptopstore.security.JwtAuthenticationEntryPoint;
import org.akira.laptopstore.security.SecurityConfig;
import org.akira.laptopstore.security.filter.JwtAuthenticationFilter;
import org.akira.laptopstore.security.jwt.JwtTokenProvider;
import org.akira.laptopstore.security.principal.CustomUserDetails;
import org.akira.laptopstore.security.principal.CustomUserDetailsService;
import org.akira.laptopstore.user.dto.AddressResponse;
import org.akira.laptopstore.user.dto.ChangePasswordRequest;
import org.akira.laptopstore.user.dto.CreateAddressRequest;
import org.akira.laptopstore.user.dto.SendEmailOtpRequest;
import org.akira.laptopstore.user.dto.SendEmailOtpResponse;
import org.akira.laptopstore.user.dto.UpdateAddressRequest;
import org.akira.laptopstore.user.dto.UpdateProfileRequest;
import org.akira.laptopstore.user.dto.UserProfileResponse;
import org.akira.laptopstore.user.dto.VerifyEmailOtpRequest;
import org.akira.laptopstore.user.service.AddressService;
import org.akira.laptopstore.user.service.UserEmailVerificationService;
import org.akira.laptopstore.user.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class})
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private AddressService addressService;

    @MockitoBean
    private UserEmailVerificationService emailVerificationService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    private CustomUserDetails createUserPrincipal(Long id) {
        return new CustomUserDetails(
                id,
                "user" + id,
                "user" + id + "@example.com",
                "hashedpassword",
                0,
                "ACTIVE",
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
    }

    @Test
    @DisplayName("GET /api/v1/me - Chưa đăng nhập trả về 401 Unauthorized")
    void getProfile_unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(userService);
    }

    @Test
    @DisplayName("GET /api/v1/me - Đã đăng nhập trả về 200 OK cùng thông tin UserProfile")
    void getProfile_authenticated_returns200() throws Exception {
        CustomUserDetails principal = createUserPrincipal(10L);
        UserProfileResponse response = UserProfileResponse.builder()
                .id(10L)
                .email("user10@example.com")
                .fullName("Nguyen Van Ten")
                .phone("0987654321")
                .status("ACTIVE")
                .roles(Set.of("ROLE_USER"))
                .createdAt(Instant.now())
                .build();

        when(userService.getProfile(10L)).thenReturn(response);

        mockMvc.perform(get("/api/v1/me").with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10L))
                .andExpect(jsonPath("$.email").value("user10@example.com"))
                .andExpect(jsonPath("$.fullName").value("Nguyen Van Ten"));

        verify(userService).getProfile(10L);
    }

    @Test
    @DisplayName("PATCH /api/v1/me - Cập nhật thông tin cá nhân trả về 200 OK")
    void updateProfile_authenticated_returns200() throws Exception {
        CustomUserDetails principal = createUserPrincipal(10L);
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setFullName("Nguyen Van Updated");
        request.setPhone("0912345678");

        UserProfileResponse response = UserProfileResponse.builder()
                .id(10L)
                .email("user10@example.com")
                .fullName("Nguyen Van Updated")
                .phone("0912345678")
                .status("ACTIVE")
                .roles(Set.of("ROLE_USER"))
                .build();

        when(userService.updateProfile(eq(10L), any(UpdateProfileRequest.class))).thenReturn(response);

        mockMvc.perform(patch("/api/v1/me")
                        .with(user(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Nguyen Van Updated"));

        verify(userService).updateProfile(eq(10L), any(UpdateProfileRequest.class));
    }

    @Test
    @DisplayName("PATCH /api/v1/me - Số điện thoại không đúng chuẩn Việt Nam trả 400 Bad Request")
    void updateProfile_invalidPhone_returns400() throws Exception {
        CustomUserDetails principal = createUserPrincipal(10L);
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setFullName("Nguyen Van A");
        request.setPhone("0123456789");

        mockMvc.perform(patch("/api/v1/me")
                        .with(user(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(userService);
    }

    @Test
    @DisplayName("POST /api/v1/me/addresses - Số điện thoại không hợp lệ trả 400 Bad Request")
    void createAddress_invalidPhone_returns400() throws Exception {
        CustomUserDetails principal = createUserPrincipal(10L);
        CreateAddressRequest request = new CreateAddressRequest();
        request.setRecipientName("Nguyen Van Ten");
        request.setPhone("12345abc");
        request.setStreet("123 Nguyen Hue");
        request.setCity("TP. Ho Chi Minh");

        mockMvc.perform(post("/api/v1/me/addresses")
                        .with(user(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(addressService);
    }

    @Test
    @DisplayName("GET /api/v1/me/addresses - Lấy danh sách địa chỉ của người dùng hiện tại")
    void getAddresses_returns200() throws Exception {
        CustomUserDetails principal = createUserPrincipal(10L);
        AddressResponse addr = AddressResponse.builder()
                .id(1L)
                .userId(10L)
                .recipientName("Nguyen Van Ten")
                .phone("0987654321")
                .city("TP. Hồ Chí Minh")
                .isDefault(true)
                .build();

        when(addressService.getUserAddresses(10L)).thenReturn(List.of(addr));

        mockMvc.perform(get("/api/v1/me/addresses").with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].recipientName").value("Nguyen Van Ten"));

        verify(addressService).getUserAddresses(10L);
    }

    @Test
    @DisplayName("POST /api/v1/me/addresses - Thêm mới địa chỉ trả về 201 Created")
    void createAddress_returns201() throws Exception {
        CustomUserDetails principal = createUserPrincipal(10L);
        CreateAddressRequest request = new CreateAddressRequest();
        request.setRecipientName("Nguyen Van Ten");
        request.setPhone("0987654321");
        request.setStreet("123 Nguyen Hue");
        request.setWard("Ben Nghe");
        request.setDistrict("Quan 1");
        request.setCity("TP. Ho Chi Minh");
        request.setIsDefault(true);

        AddressResponse addr = AddressResponse.builder()
                .id(2L)
                .userId(10L)
                .recipientName("Nguyen Van Ten")
                .phone("0987654321")
                .city("TP. Ho Chi Minh")
                .isDefault(true)
                .build();

        when(addressService.createAddress(eq(10L), any(CreateAddressRequest.class))).thenReturn(addr);

        mockMvc.perform(post("/api/v1/me/addresses")
                        .with(user(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(2L))
                .andExpect(jsonPath("$[0]").doesNotExist());

        verify(addressService).createAddress(eq(10L), any(CreateAddressRequest.class));
    }

    @Test
    @DisplayName("POST /api/v1/me/avatar - Tải lên ảnh đại diện trả về 200 OK")
    void uploadAvatar_authenticated_returns200() throws Exception {
        CustomUserDetails principal = createUserPrincipal(10L);
        MockMultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", new byte[]{1, 2, 3});
        UserProfileResponse response = UserProfileResponse.builder()
                .id(10L)
                .avatarUrl("/api/v1/users/10/avatar?v=123")
                .build();

        when(userService.uploadAvatar(eq(10L), any())).thenReturn(response);

        mockMvc.perform(multipart("/api/v1/me/avatar").file(file).with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").value("/api/v1/users/10/avatar?v=123"));

        verify(userService).uploadAvatar(eq(10L), any());
    }

    @Test
    @DisplayName("POST /api/v1/me/email/send-otp - Gửi mã xác thực Gmail trả về 200 OK")
    void sendEmailOtp_authenticated_returns200() throws Exception {
        CustomUserDetails principal = createUserPrincipal(10L);
        SendEmailOtpRequest request = new SendEmailOtpRequest();
        request.setEmail("phunv@gmail.com");

        SendEmailOtpResponse response = SendEmailOtpResponse.builder()
                .email("phunv@gmail.com")
                .expiresInSeconds(300)
                .resendCooldownSeconds(60)
                .message("Đã gửi mã xác thực")
                .build();

        when(emailVerificationService.sendEmailOtp(eq(10L), any(SendEmailOtpRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/me/email/send-otp")
                        .with(user(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("phunv@gmail.com"))
                .andExpect(jsonPath("$.expiresInSeconds").value(300));
    }

    @Test
    @DisplayName("POST /api/v1/me/email/verify-otp - Xác thực OTP Gmail trả về 200 OK cùng hồ sơ mới")
    void verifyEmailOtp_authenticated_returns200() throws Exception {
        CustomUserDetails principal = createUserPrincipal(10L);
        VerifyEmailOtpRequest request = new VerifyEmailOtpRequest();
        request.setEmail("phunv@gmail.com");
        request.setOtp("123456");

        UserProfileResponse response = UserProfileResponse.builder()
                .id(10L)
                .email("phunv@gmail.com")
                .build();

        when(emailVerificationService.verifyEmailOtp(eq(10L), any(VerifyEmailOtpRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/me/email/verify-otp")
                        .with(user(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("phunv@gmail.com"));
    }

    @Test
    @DisplayName("POST /api/v1/me/password/send-otp - Gửi mã OTP đổi mật khẩu qua Gmail trả 200 OK")
    void sendPasswordChangeOtp_authenticated_returns200() throws Exception {
        CustomUserDetails principal = createUserPrincipal(10L);
        SendEmailOtpRequest request = new SendEmailOtpRequest();
        request.setEmail("phunv@gmail.com");

        SendEmailOtpResponse response = SendEmailOtpResponse.builder()
                .email("phunv@gmail.com")
                .expiresInSeconds(300)
                .resendCooldownSeconds(60)
                .message("Đã gửi mã xác thực đổi mật khẩu")
                .build();

        when(emailVerificationService.sendPasswordChangeOtp(eq(10L), any(SendEmailOtpRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/me/password/send-otp")
                        .with(user(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("phunv@gmail.com"));
    }

    @Test
    @DisplayName("POST /api/v1/me/password - Đổi mật khẩu thành công trả 200 OK")
    void changePassword_authenticated_returns200() throws Exception {
        CustomUserDetails principal = createUserPrincipal(10L);
        ChangePasswordRequest request = new ChangePasswordRequest();
        request.setCurrentPassword("OldPass123");
        request.setNewPassword("NewPass456");
        request.setEmail("phunv@gmail.com");
        request.setOtp("123456");

        mockMvc.perform(post("/api/v1/me/password")
                        .with(user(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").exists());

        verify(emailVerificationService).changePassword(eq(10L), any(ChangePasswordRequest.class));
    }

    @Test
    @DisplayName("PATCH /api/v1/me/addresses/{id} - Chỉnh sửa địa chỉ trả về 200 OK")
    void updateAddress_returns200() throws Exception {
        CustomUserDetails principal = createUserPrincipal(10L);
        UpdateAddressRequest request = new UpdateAddressRequest();
        request.setRecipientName("Tran Van Moi");
        request.setPhone("0912345678");
        request.setStreet("456 Le Loi");
        request.setCity("TP. Ho Chi Minh");
        request.setIsDefault(true);

        AddressResponse addr = AddressResponse.builder()
                .id(2L)
                .userId(10L)
                .recipientName("Tran Van Moi")
                .phone("0912345678")
                .street("456 Le Loi")
                .city("TP. Ho Chi Minh")
                .isDefault(true)
                .build();

        when(addressService.updateAddress(eq(10L), eq(2L), any(UpdateAddressRequest.class))).thenReturn(addr);

        mockMvc.perform(patch("/api/v1/me/addresses/2")
                        .with(user(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipientName").value("Tran Van Moi"))
                .andExpect(jsonPath("$.isDefault").value(true));

        verify(addressService).updateAddress(eq(10L), eq(2L), any(UpdateAddressRequest.class));
    }

    @Test
    @DisplayName("DELETE /api/v1/me/addresses/{id} - Xóa địa chỉ trả về 204 No Content")
    void deleteAddress_returns204() throws Exception {
        CustomUserDetails principal = createUserPrincipal(10L);

        mockMvc.perform(delete("/api/v1/me/addresses/2")
                        .with(user(principal)))
                .andExpect(status().isNoContent());

        verify(addressService).deleteAddress(10L, 2L);
    }
}
