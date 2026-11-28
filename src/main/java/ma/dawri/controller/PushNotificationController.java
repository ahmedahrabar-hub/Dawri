package ma.dawri.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.dawri.dto.PushConfigResponse;
import ma.dawri.dto.PushSubscriptionRequest;
import ma.dawri.service.PushNotificationService;
import ma.dawri.service.push.WebPushClient;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PushNotificationController {
    private final WebPushClient push;
    private final PushNotificationService service;

    @GetMapping("/api/push/config")
    public PushConfigResponse configuration() {
        return new PushConfigResponse(push.actif(), push.clePublique());
    }

    @PutMapping("/api/tickets/{token}/push-subscription")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void abonner(@PathVariable String token, @Valid @RequestBody PushSubscriptionRequest demande) {
        service.abonner(token, demande);
    }
}
