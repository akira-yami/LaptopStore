package org.akira.laptopstore.user.service;

import org.akira.laptopstore.user.dto.AvatarBinary;
import org.akira.laptopstore.user.dto.ChangeUserRolesRequest;
import org.akira.laptopstore.user.dto.ChangeUserStatusRequest;
import org.akira.laptopstore.user.dto.UpdateProfileRequest;
import org.akira.laptopstore.user.dto.UserProfileResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface UserService {
    UserProfileResponse getProfile(Long userId);
    UserProfileResponse updateProfile(Long userId, UpdateProfileRequest request);
    UserProfileResponse uploadAvatar(Long userId, MultipartFile file);
    AvatarBinary getAvatar(Long userId);
    List<UserProfileResponse> getAllUsers();
    UserProfileResponse updateUserStatus(Long actorId, Long userId, ChangeUserStatusRequest request);
    UserProfileResponse updateUserRoles(Long actorId, Long userId, ChangeUserRolesRequest request);
}
