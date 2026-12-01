package org.akira.laptopstore.user.dto;

/**
 * Thông tin công khai tối thiểu của người dùng hiển thị trên đánh giá sản phẩm.
 */
public record PublicUserProfile(
        Long id,
        String displayName,
        String avatarUrl
) {
}
