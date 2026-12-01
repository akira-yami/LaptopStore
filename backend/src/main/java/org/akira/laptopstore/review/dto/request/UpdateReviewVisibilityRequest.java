package org.akira.laptopstore.review.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateReviewVisibilityRequest {
    @NotNull
    private Boolean visible;

    @Size(max = 500, message = "Ghi chú kiểm duyệt tối đa 500 ký tự")
    private String note;
}
