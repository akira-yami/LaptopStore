package org.akira.laptopstore.catalog.event;

/**
 * Sự kiện nội bộ phát ra khi sản phẩm hoặc biến thể thay đổi để đồng bộ embedding AI sau commit.
 */
public record CatalogProductChangedEvent(Long productId, ChangeType changeType) {
    public enum ChangeType {
        UPSERT,
        STATUS_CHANGED
    }
}
