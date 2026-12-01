package org.akira.laptopstore.user.service;

import java.util.Collection;
import java.util.Map;

import org.akira.laptopstore.common.dto.PageResponse;
import org.akira.laptopstore.user.dto.AvatarBinary;
import org.akira.laptopstore.user.dto.ChangeUserRolesRequest;
import org.akira.laptopstore.user.dto.ChangeUserStatusRequest;
import org.akira.laptopstore.user.dto.PublicUserProfile;
import org.akira.laptopstore.user.dto.UpdateProfileRequest;
import org.akira.laptopstore.user.dto.UserProfileResponse;
import org.springframework.web.multipart.MultipartFile;

public interface UserService {
    UserProfileResponse getProfile(Long userId);

    UserProfileResponse updateProfile(Long userId, UpdateProfileRequest request);

    UserProfileResponse uploadAvatar(Long userId, MultipartFile file);

    AvatarBinary getAvatar(Long userId);

    Map<Long, PublicUserProfile> getPublicProfiles(Collection<Long> userIds);

    PageResponse<UserProfileResponse> getAllUsers(int page, int size, String keyword, String status, String role);

    UserProfileResponse updateUserStatus(Long actorId, Long userId, ChangeUserStatusRequest request);

    UserProfileResponse updateUserRoles(Long actorId, Long userId, ChangeUserRolesRequest request);
}
