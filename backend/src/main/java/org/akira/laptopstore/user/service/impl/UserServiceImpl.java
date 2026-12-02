package org.akira.laptopstore.user.service.impl;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

import org.akira.laptopstore.common.dto.PageResponse;
import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.exception.ResourceNotFoundException;
import org.akira.laptopstore.exception.UnauthenticatedException;
import org.akira.laptopstore.exception.ValidationException;
import org.akira.laptopstore.user.dto.AvatarBinary;
import org.akira.laptopstore.user.dto.ChangeUserRolesRequest;
import org.akira.laptopstore.user.dto.ChangeUserStatusRequest;
import org.akira.laptopstore.user.dto.PublicUserProfile;
import org.akira.laptopstore.user.dto.UpdateProfileRequest;
import org.akira.laptopstore.user.dto.UserProfileResponse;
import org.akira.laptopstore.user.entity.Role;
import org.akira.laptopstore.user.entity.User;
import org.akira.laptopstore.user.entity.UserAvatar;
import org.akira.laptopstore.user.repository.RoleRepository;
import org.akira.laptopstore.user.repository.UserAvatarRepository;
import org.akira.laptopstore.user.repository.UserRepository;
import org.akira.laptopstore.user.repository.UserSpecs;
import org.akira.laptopstore.user.service.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private static final Map<String, Integer> ROLE_HIERARCHY = Map.of(
            "ROLE_USER", 1,
            "ROLE_STAFF", 2,
            "ROLE_ADMIN", 3);

    private static final Set<String> ALLOWED_STATUSES = Set.of("ACTIVE", "LOCKED", "SUSPENDED");
    private static final long MAX_AVATAR_BYTES = 2L * 1024 * 1024;
    private static final long MAX_AVATAR_PIXELS = 16_000_000L;

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserAvatarRepository userAvatarRepository;

    @Override
    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(Long userId) {
        User user = findUserOrThrow(userId);
        return toProfileResponse(user);
    }

    @Override
    @Transactional
    public UserProfileResponse updateProfile(Long userId, UpdateProfileRequest request) {
        User user = findUserOrThrow(userId);

        if (request.getFullName() != null) {
            user.setFullName(request.getFullName().trim());
        }
        if (request.getPhone() != null) {
            String trimmedPhone = request.getPhone().trim();
            if (!trimmedPhone.isEmpty()
                    && !org.akira.laptopstore.common.validation.VietnamPhoneValidator.isValid(trimmedPhone)) {
                throw new ValidationException(
                        "Số điện thoại không hợp lệ (dùng 10 số Việt Nam đầu 03, 05, 07, 08, 09 hoặc +84)");
            }
            user.setPhone(trimmedPhone.isEmpty() ? null
                    : org.akira.laptopstore.common.validation.VietnamPhoneValidator.normalize(trimmedPhone));
        }

        User updated = userRepository.save(user);
        return toProfileResponse(updated);
    }

    @Override
    @Transactional
    public UserProfileResponse uploadAvatar(Long userId, MultipartFile file) {
        AvatarBinary parsed = readAndValidateAvatar(file);
        User user = findUserOrThrow(userId);
        Instant now = Instant.now();

        UserAvatar avatar = userAvatarRepository.findById(userId)
                .orElseGet(() -> UserAvatar.builder().userId(userId).build());
        avatar.setContentType(parsed.contentType());
        avatar.setContent(parsed.content());
        avatar.setUpdatedAt(now);
        userAvatarRepository.save(avatar);

        user.setAvatarUrl("/api/v1/users/" + userId + "/avatar?v=" + now.toEpochMilli());
        User updated = userRepository.save(user);
        return toProfileResponse(updated);
    }

    @Override
    @Transactional(readOnly = true)
    public AvatarBinary getAvatar(Long userId) {
        UserAvatar avatar = userAvatarRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Avatar not found for user: " + userId));
        return new AvatarBinary(avatar.getContentType(), avatar.getContent());
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, PublicUserProfile> getPublicProfiles(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        Set<Long> distinctIds = userIds.stream()
                .filter(id -> id != null && id > 0)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (distinctIds.isEmpty()) {
            return Map.of();
        }
        return userRepository.findAllById(distinctIds).stream()
                .collect(Collectors.toMap(
                        User::getId,
                        user -> new PublicUserProfile(
                                user.getId(),
                                resolvePublicDisplayName(user),
                                user.getAvatarUrl())));
    }

    private String resolvePublicDisplayName(User user) {
        if (StringUtils.hasText(user.getFullName())) {
            return user.getFullName().trim();
        }
        if (StringUtils.hasText(user.getUsername())) {
            return user.getUsername().trim();
        }
        return "Khách đã mua";
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<UserProfileResponse> getAllUsers(int page, int size, String keyword, String status,
            String role) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size <= 0 ? 20 : size));
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "id"));

        String trimmedKeyword = keyword == null || keyword.trim().isEmpty() ? null : keyword.trim();

        String normalizedStatus = status == null || status.trim().isEmpty()
                ? null
                : status.trim().toUpperCase(Locale.ROOT);
        if (normalizedStatus != null && !ALLOWED_STATUSES.contains(normalizedStatus)) {
            throw new ValidationException("Trạng thái tài khoản không hợp lệ: " + normalizedStatus);
        }

        String normalizedRole = role == null || role.trim().isEmpty()
                ? null
                : role.trim().toUpperCase(Locale.ROOT);
        if (normalizedRole != null && !ROLE_HIERARCHY.containsKey(normalizedRole)) {
            throw new ValidationException("Vai trò không hợp lệ: " + normalizedRole);
        }

        Page<User> userPage = userRepository.findAll(
                UserSpecs.filterBy(trimmedKeyword, normalizedStatus, normalizedRole),
                pageable);
        return PageResponse.from(userPage.map(this::toProfileResponse));
    }

    @Override
    @Transactional
    public UserProfileResponse updateUserStatus(Long actorId, Long userId, ChangeUserStatusRequest request) {
        if (request == null || request.getStatus() == null || request.getStatus().isBlank()) {
            throw new ValidationException("Trạng thái tài khoản không được để trống");
        }
        String normalizedStatus = request.getStatus().trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_STATUSES.contains(normalizedStatus)) {
            throw new ValidationException("Trạng thái tài khoản không hợp lệ: " + normalizedStatus);
        }

        UserManagementContext ctx = authorizeTargetManagement(
                actorId,
                userId,
                "Không thể tự thay đổi trạng thái tài khoản của chính mình",
                "Role ngang cấp hoặc thấp hơn không có quyền khóa/thay đổi trạng thái tài khoản này");

        ctx.target().setStatus(normalizedStatus);
        // Invalidate tokens immediately if user is disabled or locked
        ctx.target().setTokenVersion(ctx.target().getTokenVersion() + 1);

        User updated = userRepository.save(ctx.target());
        return toProfileResponse(updated);
    }

    @Override
    @Transactional
    public UserProfileResponse updateUserRoles(Long actorId, Long userId, ChangeUserRolesRequest request) {
        if (request == null || request.getRoles() == null || request.getRoles().isEmpty()) {
            throw new ValidationException("Danh sách vai trò không được để trống");
        }

        UserManagementContext ctx = authorizeTargetManagement(
                actorId,
                userId,
                "Không thể tự thay đổi hoặc tự hạ quyền của chính mình",
                "Role ngang cấp hoặc thấp hơn không có quyền phân quyền hoặc phế truất tài khoản này");

        Set<String> normalizedRoles = normalizeAndValidateRequestedRoles(request.getRoles(), ctx.actorMaxRank());

        Set<Role> roles = new HashSet<>();
        for (String roleName : normalizedRoles) {
            Role role = roleRepository.findByName(roleName)
                    .orElseThrow(() -> new ResourceNotFoundException("Role not found with name: " + roleName));
            roles.add(role);
        }

        ctx.target().setRoles(roles);
        // Invalidate previous tokens so new role takes effect immediately
        ctx.target().setTokenVersion(ctx.target().getTokenVersion() + 1);

        User updated = userRepository.save(ctx.target());
        return toProfileResponse(updated);
    }

    private UserManagementContext authorizeTargetManagement(
            Long actorId,
            Long targetUserId,
            String selfActionMessage,
            String hierarchyViolationMessage) {
        if (actorId == null || actorId <= 0) {
            throw new UnauthenticatedException("Vui lòng đăng nhập để thực hiện thao tác quản trị");
        }
        if (targetUserId == null || targetUserId <= 0) {
            throw new ValidationException("ID người dùng không hợp lệ");
        }
        if (actorId.equals(targetUserId)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "FORBIDDEN_ROLE_OPERATION", selfActionMessage);
        }

        User actor = findUserOrThrow(actorId);
        User target = findUserOrThrow(targetUserId);

        int actorMaxRank = getMaxRoleRank(actor.getRoles());
        int targetMaxRank = getMaxRoleRank(target.getRoles());

        // Chỉ tài khoản có vai trò cao hơn hẳn mới được thao tác trên tài khoản đích.
        if (actorMaxRank <= 0 || targetMaxRank >= actorMaxRank) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "FORBIDDEN_ROLE_OPERATION", hierarchyViolationMessage);
        }

        return new UserManagementContext(actor, target, actorMaxRank);
    }

    private Set<String> normalizeAndValidateRequestedRoles(Set<String> rawRoles, int actorMaxRank) {
        Set<String> normalized = new HashSet<>();
        for (String rawRole : rawRoles) {
            if (rawRole == null || rawRole.isBlank()) {
                throw new ValidationException("Tên vai trò không được để trống");
            }
            String roleName = rawRole.trim().toUpperCase(Locale.ROOT);
            Integer rank = ROLE_HIERARCHY.get(roleName);
            if (rank == null) {
                throw new ValidationException("Vai trò không hợp lệ: " + roleName);
            }
            if (rank >= actorMaxRank) {
                throw new BusinessException(
                        HttpStatus.FORBIDDEN,
                        "FORBIDDEN_ROLE_OPERATION",
                        "Không có quyền gán vai trò ngang bằng hoặc cao hơn quyền hiện tại của bạn");
            }
            normalized.add(roleName);
        }
        return normalized;
    }

    private int getMaxRoleRank(Set<Role> roles) {
        if (roles == null || roles.isEmpty()) {
            return 0;
        }
        return roles.stream()
                .map(Role::getName)
                .filter(name -> name != null && !name.isBlank())
                .map(name -> name.trim().toUpperCase(Locale.ROOT))
                .mapToInt(name -> ROLE_HIERARCHY.getOrDefault(name, Integer.MAX_VALUE))
                .max()
                .orElse(0);
    }

    private User findUserOrThrow(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
    }

    private AvatarBinary readAndValidateAvatar(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() > MAX_AVATAR_BYTES) {
            throw new ValidationException("Ảnh đại diện phải là tệp ảnh hợp lệ với dung lượng tối đa 2 MB");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ValidationException("Không đọc được tệp ảnh đại diện");
        }
        if (isWebp(bytes)) {
            return new AvatarBinary("image/webp", bytes);
        }
        try (var stream = new ByteArrayInputStream(bytes);
                var input = new MemoryCacheImageInputStream(stream)) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new ValidationException("Ảnh đại diện phải có định dạng JPEG, PNG hoặc WebP hợp lệ");
            }
            var reader = readers.next();
            try {
                String contentType = switch (reader.getFormatName().toLowerCase(Locale.ROOT)) {
                    case "jpeg" -> "image/jpeg";
                    case "png" -> "image/png";
                    case "webp" -> "image/webp";
                    default ->
                        throw new ValidationException("Ảnh đại diện phải có định dạng JPEG, PNG hoặc WebP hợp lệ");
                };
                reader.setInput(input, true, true);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_AVATAR_PIXELS) {
                    throw new ValidationException("Kích thước ảnh đại diện vượt quá giới hạn cho phép");
                }
                reader.read(0);
                return new AvatarBinary(contentType, bytes);
            } finally {
                reader.dispose();
            }
        } catch (IOException ex) {
            throw new ValidationException("Ảnh đại diện không hợp lệ hoặc bị hỏng");
        }
    }

    private boolean isWebp(byte[] bytes) {
        return bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
    }

    private UserProfileResponse toProfileResponse(User user) {
        return UserProfileResponse.builder()
                .id(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .phone(user.getPhone())
                .avatarUrl(user.getAvatarUrl())
                .status(user.getStatus())
                .roles(user.getRoles().stream().map(Role::getName).collect(Collectors.toSet()))
                .createdAt(user.getCreatedAt())
                .build();
    }

    private record UserManagementContext(User actor, User target, int actorMaxRank) {
    }
}
