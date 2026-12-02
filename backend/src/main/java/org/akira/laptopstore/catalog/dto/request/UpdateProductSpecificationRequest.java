package org.akira.laptopstore.catalog.dto.request;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateProductSpecificationRequest {

    @Size(max = 255, message = "CPU không được vượt quá 255 ký tự")
    private String cpu;

    @Size(max = 255, message = "GPU không được vượt quá 255 ký tự")
    private String gpu;

    @Size(max = 255, message = "Kích thước màn hình không được vượt quá 255 ký tự")
    private String screenSize;

    @Size(max = 255, message = "Độ phân giải màn hình không được vượt quá 255 ký tự")
    private String screenResolution;

    @Size(max = 255, message = "Tần số quét không được vượt quá 255 ký tự")
    private String refreshRate;

    @Size(max = 255, message = "Pin không được vượt quá 255 ký tự")
    private String battery;

    @Size(max = 255, message = "Trọng lượng không được vượt quá 255 ký tự")
    private String weight;

    @Size(max = 255, message = "Hệ điều hành không được vượt quá 255 ký tự")
    private String os;
}
