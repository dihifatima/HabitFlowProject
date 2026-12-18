package org.emsi.HabitFlowProject.controller.facade;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.controller.dto.*;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.service.facade.NotificationInboxService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@PreAuthorize("hasAuthority('CLIENT')")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationInboxService notificationInboxService;

    // ---------- EXISTANT (inchangé) ----------

    @GetMapping
    public ResponseEntity<List<NotificationResponse>> getNotifications(
            @AuthenticationPrincipal Client client) {
        return ResponseEntity.ok(notificationInboxService.getNotifications(client));
    }

    // NB : renvoie la LISTE des non lues (nom trompeur conservé pour ne pas casser le front).
    // Le vrai compteur est sur /unread/count.
    @GetMapping("/unread-count")
    public ResponseEntity<List<NotificationResponse>> getUnreadNotifications(
            @AuthenticationPrincipal Client client) {
        return ResponseEntity.ok(notificationInboxService.getUnreadNotifications(client));
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<String> markAsRead(
            @PathVariable Long id,
            @AuthenticationPrincipal Client client) {
        notificationInboxService.markAsRead(id, client);
        return ResponseEntity.ok("Notification marquée comme lue");
    }

    @PostMapping("/tokens")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void registerToken(
            @AuthenticationPrincipal Client client,
            @Valid @RequestBody PushTokenRequest request) {
        notificationInboxService.registerToken(client, request.token());
    }

    @DeleteMapping("/tokens")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unregisterToken(
            @AuthenticationPrincipal Client client,
            @Valid @RequestBody PushTokenRequest request) {
        notificationInboxService.unregisterToken(client, request.token());
    }

    // ---------- AJOUTS (US 6.3) ----------

    /** Liste paginée, plus récentes d'abord : GET /api/notifications/paged?page=0&size=20 */
    @GetMapping("/paged")
    public ResponseEntity<PageResponse<NotificationResponse>> getNotificationsPage(
            @AuthenticationPrincipal Client client,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(notificationInboxService.getNotificationsPage(client, page, size));
    }

    /** Nombre de notifications non lues (badge). */
    @GetMapping("/unread/count")
    public ResponseEntity<UnreadCountResponse> countUnread(@AuthenticationPrincipal Client client) {
        return ResponseEntity.ok(new UnreadCountResponse(notificationInboxService.countUnread(client)));
    }

    /** Détail d'une notification (ouverture depuis la push). */
    @GetMapping("/{id}")
    public ResponseEntity<NotificationResponse> getById(
            @PathVariable Long id,
            @AuthenticationPrincipal Client client) {
        return ResponseEntity.ok(notificationInboxService.getById(id, client));
    }

    /** Tout marquer comme lu. */
    @PatchMapping("/read-all")
    public ResponseEntity<Map<String, Integer>> markAllAsRead(@AuthenticationPrincipal Client client) {
        return ResponseEntity.ok(Map.of("updated", notificationInboxService.markAllAsRead(client)));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @AuthenticationPrincipal Client client) {
        notificationInboxService.delete(id, client);
    }

    /** Envoie une push de test aux appareils du client connecté. */
    @PostMapping("/test")
    public ResponseEntity<TestPushResponse> sendTest(@AuthenticationPrincipal Client client) {
        return ResponseEntity.ok(notificationInboxService.sendTestNotification(client));
    }
}
