package org.akira.laptopstore.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AIChatRequest {
    @NotBlank(message = "Prompt cannot be empty")
    @Size(max = 2000)
    private String prompt;
    @Size(max = 500)
    private String systemInstruction;
}
