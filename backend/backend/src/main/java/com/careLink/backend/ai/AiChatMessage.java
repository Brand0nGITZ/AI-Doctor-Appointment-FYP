package com.careLink.backend.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AiChatMessage(
        @NotBlank(message = "Role is required")
        @Pattern(regexp = "user|assistant", message = "Role must be user or assistant")
        String role,
        @NotBlank(message = "Message text is required")
        @Size(max = 4000, message = "Message text must not exceed 4000 characters")
        String text
) {
}
