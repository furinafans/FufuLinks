package blog.furina.links.modules.review.ai;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/ai-settings")
@RequiredArgsConstructor
public class AiModelSettingsController {
    private final AiModelSettingsService service;
    private final AiReviewClient client;

    @GetMapping
    public ResponseEntity<AiModelSettingsService.View> read() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.view());
    }

    @PatchMapping
    public ResponseEntity<AiModelSettingsService.View> update(
            @Valid @RequestBody AiModelSettingsService.SettingsChange change) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.update(change));
    }

    @PostMapping("/models")
    public ResponseEntity<AiModelSettingsService.View> addProfile(@Valid @RequestBody AiModelSettingsService.Draft draft) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.addProfile(draft));
    }

    @PatchMapping("/models/{id}")
    public ResponseEntity<AiModelSettingsService.View> updateProfile(@PathVariable @Positive long id,
            @Valid @RequestBody AiModelSettingsService.Draft draft) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.updateProfile(id, draft));
    }

    @DeleteMapping("/models/{id}")
    public ResponseEntity<AiModelSettingsService.View> deleteProfile(@PathVariable @Positive long id,
            @RequestParam @PositiveOrZero long revision, @RequestParam @PositiveOrZero long settingsRevision) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.deleteProfile(id, revision, settingsRevision));
    }

    @PostMapping("/test")
    public ResponseEntity<AiReviewClient.ModelTest> test(@Valid @RequestBody AiModelSettingsService.Draft draft)
            throws InterruptedException {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(client.testModel(service.modelForTest(draft)));
    }
}
