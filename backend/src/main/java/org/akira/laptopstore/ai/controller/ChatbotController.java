package org.akira.laptopstore.ai.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.akira.laptopstore.ai.dto.ContextualChatRequest;
import org.akira.laptopstore.ai.dto.ContextualChatResponse;
import org.akira.laptopstore.ai.dto.EmbeddingStatusResponse;
import org.akira.laptopstore.ai.service.ChatbotService;
import org.akira.laptopstore.ai.service.ProductEmbeddingService;
import org.akira.laptopstore.security.principal.CustomUserDetails;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/v1/chatbot", "/api/v1/admin/chatbot"})
@RequiredArgsConstructor
@Validated
public class ChatbotController {

    private final ChatbotService chatbotService;
    private final ProductEmbeddingService productEmbeddingService;

    @PostMapping("/chat")
    public ResponseEntity<String> chat(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            HttpServletRequest httpRequest,
            @RequestParam @NotBlank @Size(max = 2000) String query,
            @RequestParam @NotBlank @Size(max = 100) String conversationId
    ) {
        if (userDetails != null) {
            return ResponseEntity.ok(chatbotService.chat(query, conversationId, userDetails.getId()));
        }
        return ResponseEntity.ok(chatbotService.chat(query, conversationId, null, guestSessionId(httpRequest)));
    }

    @PostMapping("/contextual-chat")
    public ResponseEntity<ContextualChatResponse> contextualChat(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            HttpServletRequest httpRequest,
            @Valid @RequestBody ContextualChatRequest request
    ) {
        if (userDetails != null) {
            return ResponseEntity.ok(chatbotService.contextualChat(request, userDetails.getId()));
        }
        return ResponseEntity.ok(chatbotService.contextualChat(request, null, guestSessionId(httpRequest)));
    }

    private String guestSessionId(HttpServletRequest request) {
        var session = request.getSession(true);
        if (session.isNew()) {
            session.setMaxInactiveInterval(30 * 60);
        }
        return session.getId();
    }

    @PostMapping("/index-product/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> indexProduct(@PathVariable Long id) {
        productEmbeddingService.indexProduct(id);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/index-product/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteProductEmbedding(@PathVariable Long id) {
        productEmbeddingService.deleteProductEmbedding(id);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/index-all")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Integer> indexAllProducts() {
        return ResponseEntity.ok(productEmbeddingService.indexAllProducts());
    }

    @GetMapping("/embedding-status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<EmbeddingStatusResponse> getEmbeddingStatus() {
        return ResponseEntity.ok(productEmbeddingService.getEmbeddingStatus());
    }
}
